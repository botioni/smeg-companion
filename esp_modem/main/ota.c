// OTA prin Bridge (telefon): ESP descarca firmware-ul servit de Bridge la
// http://<bridge>:8080/fw/smeg_modem.bin si scrie in cealalta partitie ota_x.
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_err.h"
#include "esp_http_client.h"
#include "esp_ota_ops.h"
#include "esp_system.h"
#include "sdkconfig.h"
#include "ota.h"
#include "fw_ver.h"

static const char *TAG = "ota";

static char s_gw[48];
static volatile int s_state;
static volatile int s_progress;
static volatile int s_remote;

enum {
    ST_IDLE = 0, ST_CHECK, ST_LATEST, ST_NEW, ST_DOWN, ST_DONE,
    ST_FAIL, ST_NOHOST, ST_NOPART
};

void ota_set_gateway(const char *gw_ip)
{
    if (!gw_ip || !gw_ip[0]) return;
    strncpy(s_gw, gw_ip, sizeof(s_gw) - 1);
    s_gw[sizeof(s_gw) - 1] = 0;
    if (s_state == ST_NOHOST || s_state == ST_IDLE) s_state = ST_IDLE;
}

static const char *bridge_host(void)
{
    if (CONFIG_SMEG_BRIDGE_HOST[0] != 0) return CONFIG_SMEG_BRIDGE_HOST;
    return s_gw[0] ? s_gw : NULL;
}

int ota_version(void)
{
    return SMEG_FW_VERSION;
}

void ota_mark_valid(void)
{
    const esp_partition_t *run = esp_ota_get_running_partition();
    esp_ota_img_states_t st;
    if (run && esp_ota_get_state_partition(run, &st) == ESP_OK) {
        if (st == ESP_OTA_IMG_PENDING_VERIFY) {
            esp_err_t e = esp_ota_mark_app_valid_cancel_rollback();
            ESP_LOGI(TAG, "rollback cancelled (%d)", e);
        }
    }
}

static int http_get(const char *url, char *out, int outsz, int timeout_ms)
{
    esp_http_client_config_t cfg = {
        .url = url,
        .method = HTTP_METHOD_GET,
        .timeout_ms = timeout_ms,
        .buffer_size = 1024,
    };
    esp_http_client_handle_t c = esp_http_client_init(&cfg);
    if (!c) return -1;
    int total = 0;
    esp_err_t e = esp_http_client_open(c, 0);
    if (e == ESP_OK) {
        esp_http_client_fetch_headers(c);
        int status = esp_http_client_get_status_code(c);
        if (status == 200) {
            int n;
            while (out && total < outsz - 1 &&
                   (n = esp_http_client_read(c, out + total, outsz - 1 - total)) > 0) {
                total += n;
            }
            if (out) out[total] = 0;
        } else {
            total = -status;
        }
    } else {
        total = -1000;
    }
    esp_http_client_cleanup(c);
    return total;
}

static int parse_int_after(const char *body, const char *key)
{
    const char *p = strstr(body, key);
    if (!p) return -1;
    p += strlen(key);
    while (*p == ' ' || *p == ':' || *p == '"') p++;
    return atoi(p);
}

static esp_err_t do_update(const char *host)
{
    char url[160];
    snprintf(url, sizeof url, "http://%s:8080/fw/smeg_modem.bin", host);
    const esp_partition_t *part = esp_ota_get_next_update_partition(NULL);
    if (!part) {
        ESP_LOGE(TAG, "no update partition");
        s_state = ST_NOPART;
        return ESP_ERR_NOT_FOUND;
    }
    esp_ota_handle_t h = 0;
    esp_err_t e = esp_ota_begin(part, OTA_WITH_SEQUENTIAL_WRITES, &h);
    if (e != ESP_OK) {
        ESP_LOGE(TAG, "ota_begin %d", e);
        s_state = ST_FAIL;
        return e;
    }

    esp_http_client_config_t cfg = {
        .url = url,
        .method = HTTP_METHOD_GET,
        .timeout_ms = 15000,
        .buffer_size = 4096,
    };
    esp_http_client_handle_t c = esp_http_client_init(&cfg);
    if (!c) {
        esp_ota_abort(h);
        s_state = ST_FAIL;
        return ESP_FAIL;
    }
    if (esp_http_client_open(c, 0) != ESP_OK) {
        esp_http_client_cleanup(c);
        esp_ota_abort(h);
        s_state = ST_FAIL;
        return ESP_FAIL;
    }
    esp_http_client_fetch_headers(c);
    int status = esp_http_client_get_status_code(c);
    int clen = esp_http_client_get_content_length(c);
    if (status != 200) {
        ESP_LOGE(TAG, "http %d", status);
        esp_http_client_cleanup(c);
        esp_ota_abort(h);
        s_state = ST_FAIL;
        return ESP_FAIL;
    }
    uint8_t *buf = malloc(4096);
    if (!buf) {
        esp_http_client_cleanup(c);
        esp_ota_abort(h);
        s_state = ST_FAIL;
        return ESP_ERR_NO_MEM;
    }
    int written = 0, n = 0;
    s_state = ST_DOWN;
    s_progress = 0;
    while ((n = esp_http_client_read(c, (char *)buf, 4096)) > 0) {
        e = esp_ota_write(h, buf, n);
        if (e != ESP_OK) {
            ESP_LOGE(TAG, "ota_write %d", e);
            break;
        }
        written += n;
        if (clen > 0) {
            s_progress = (written * 100) / clen;
            if (s_progress > 99) s_progress = 99;
        }
    }
    free(buf);
    esp_http_client_cleanup(c);
    if (e == ESP_OK && n < 0) e = ESP_FAIL;
    if (e == ESP_OK && clen > 0 && written != clen) {
        ESP_LOGE(TAG, "short read %d/%d", written, clen);
        e = ESP_FAIL;
    }
    if (e != ESP_OK) {
        esp_ota_abort(h);
        s_state = ST_FAIL;
        return e;
    }
    e = esp_ota_end(h);
    if (e != ESP_OK) {
        ESP_LOGE(TAG, "ota_end %d", e);
        s_state = ST_FAIL;
        return e;
    }
    e = esp_ota_set_boot_partition(part);
    if (e != ESP_OK) {
        ESP_LOGE(TAG, "set_boot %d", e);
        s_state = ST_FAIL;
        return e;
    }
    s_progress = 100;
    s_state = ST_DONE;
    ESP_LOGI(TAG, "OTA OK (%d bytes), restart", written);
    vTaskDelay(pdMS_TO_TICKS(1500));
    esp_restart();
    return ESP_OK;
}

static void ota_task(void *arg)
{
    vTaskDelay(pdMS_TO_TICKS(6000));
    while (1) {
        const char *host = bridge_host();
        if (!host || !host[0]) {
            s_state = ST_NOHOST;
        } else {
            char url[160];
            snprintf(url, sizeof url, "http://%s:8080/api/fw/check?v=%d", host, SMEG_FW_VERSION);
            char body[256] = {0};
            int r = http_get(url, body, sizeof body, 4000);
            if (r >= 0) {
                int ver = parse_int_after(body, "\"version\":");
                s_remote = ver;
                if (ver > SMEG_FW_VERSION) {
                    ESP_LOGI(TAG, "update available v%d -> v%d", SMEG_FW_VERSION, ver);
                    s_state = ST_NEW;
                    do_update(host);
                } else if (ver > 0) {
                    s_state = ST_LATEST;
                } else {
                    s_state = ST_FAIL;
                }
            } else {
                ESP_LOGD(TAG, "check fail %d", r);
                s_state = ST_FAIL;
            }
        }
        vTaskDelay(pdMS_TO_TICKS(CONFIG_SMEG_OTA_POLL_S * 1000));
    }
}

void ota_init(void)
{
    s_state = ST_IDLE;
    xTaskCreate(ota_task, "ota", 6144, NULL, 4, NULL);
}

void ota_get_status(char *buf, size_t n)
{
    if (!buf || !n) return;
    switch (s_state) {
    case ST_CHECK:  snprintf(buf, n, "OTA: verific bridge"); break;
    case ST_LATEST: snprintf(buf, n, "OTA: v%d la zi", SMEG_FW_VERSION); break;
    case ST_NEW:    snprintf(buf, n, "OTA: nou v%d", s_remote); break;
    case ST_DOWN:   snprintf(buf, n, "OTA: descarc %d%%", s_progress); break;
    case ST_DONE:   snprintf(buf, n, "OTA: gata, reboot"); break;
    case ST_FAIL:   snprintf(buf, n, "OTA: eroare (v%d)", SMEG_FW_VERSION); break;
    case ST_NOHOST: snprintf(buf, n, "OTA: astept wifi"); break;
    case ST_NOPART: snprintf(buf, n, "OTA: fara partitie"); break;
    default:        snprintf(buf, n, "OTA: ..."); break;
    }
}
