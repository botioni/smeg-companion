// Configurare WiFi (SSID/parola) in NVS + portal web pe SoftAP 192.168.4.1
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include <ctype.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_err.h"
#include "esp_system.h"
#include "nvs.h"
#include "esp_http_server.h"
#include "wifi_cfg.h"

static const char *TAG = "wificfg";
static const char *NS = "smegwifi";
static httpd_handle_t s_srv;

static bool cfg_nvs_get(nvs_handle_t h, const char *key, char *out, size_t sz)
{
    size_t len = sz;
    if (nvs_get_str(h, key, out, &len) != ESP_OK) {
        if (sz) out[0] = 0;
        return false;
    }
    return len > 1;
}

bool wifi_cfg_load(char *ssid, size_t ssid_sz, char *pass, size_t pass_sz)
{
    if (ssid && ssid_sz) ssid[0] = 0;
    if (pass && pass_sz) pass[0] = 0;
    nvs_handle_t h;
    if (nvs_open(NS, NVS_READONLY, &h) != ESP_OK) return false;
    bool ok = cfg_nvs_get(h, "ssid", ssid, ssid_sz);
    cfg_nvs_get(h, "pass", pass, pass_sz);
    nvs_close(h);
    return ok && ssid[0] != 0;
}

bool wifi_cfg_save(const char *ssid, const char *pass)
{
    if (!ssid || !ssid[0] || strlen(ssid) >= 32 || (pass && strlen(pass) >= 64)) return false;
    nvs_handle_t h;
    if (nvs_open(NS, NVS_READWRITE, &h) != ESP_OK) return false;
    esp_err_t e = nvs_set_str(h, "ssid", ssid);
    if (e == ESP_OK) e = nvs_set_str(h, "pass", pass ? pass : "");
    if (e == ESP_OK) e = nvs_commit(h);
    nvs_close(h);
    return e == ESP_OK;
}

void wifi_cfg_clear(void)
{
    nvs_handle_t h;
    if (nvs_open(NS, NVS_READWRITE, &h) == ESP_OK) {
        nvs_erase_all(h);
        nvs_commit(h);
        nvs_close(h);
    }
}

static void reboot_task(void *arg)
{
    vTaskDelay(pdMS_TO_TICKS(700));
    esp_restart();
}

void wifi_cfg_reboot_later(void)
{
    xTaskCreate(reboot_task, "reboot", 2048, NULL, 5, NULL);
}

static void url_decode(char *dst, size_t dst_sz, const char *src)
{
    size_t o = 0;
    while (*src && o + 1 < dst_sz) {
        char c = *src++;
        if (c == '+') c = ' ';
        else if (c == '%' && isxdigit((unsigned char)src[0]) && isxdigit((unsigned char)src[1])) {
            char hex[3] = {src[0], src[1], 0};
            c = (char)strtol(hex, NULL, 16);
            src += 2;
        }
        dst[o++] = c;
    }
    dst[o] = 0;
}

static const char *FORM_HTML =
    "<!doctype html><html><head><meta charset='utf-8'>"
    "<meta name='viewport' content='width=device-width,initial-scale=1'>"
    "<title>SMEG-MODEM WiFi</title>"
    "<style>body{font-family:sans-serif;background:#111;color:#eee;margin:0;padding:18px}"
    "h1{font-size:20px;color:#38bdf8}label{display:block;margin:12px 0 4px;font-size:13px;color:#aaa}"
    "input{width:100%;box-sizing:border-box;padding:10px;font-size:15px;border-radius:8px;"
    "border:1px solid #333;background:#1b1b1b;color:#fff}"
    "button{margin-top:18px;width:100%;padding:12px;font-size:15px;border-radius:8px;border:0;"
    "background:#1d5fbf;color:#fff}small{color:#888}</style></head><body>"
    "<h1>SMEG-MODEM - configurare WiFi</h1>"
    "<form method='GET' action='/save'>"
    "<label>Nume retea (SSID)</label><input name='ssid' maxlength='31' required>"
    "<label>Parola</label><input name='pass' type='password' maxlength='63'>"
    "<button type='submit'>Salveaza si conecteaza</button></form>"
    "<p><small>Dongle-ul se conecteaza la aceasta retea si ramane si cu AP-ul SMEG-MODEM pornit.</small></p>"
    "</body></html>";

static esp_err_t http_root(httpd_req_t *req)
{
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_send(req, FORM_HTML, HTTPD_RESP_USE_STRLEN);
}

static esp_err_t http_save(httpd_req_t *req)
{
    char query[256];
    char ssid[64] = {0}, pass[96] = {0}, enc[96];
    bool ok = false;
    size_t ql = httpd_req_get_url_query_len(req) + 1;
    if (ql > 1 && ql <= sizeof(query) && httpd_req_get_url_query_str(req, query, ql) == ESP_OK) {
        if (httpd_query_key_value(query, "ssid", enc, sizeof(enc)) == ESP_OK) url_decode(ssid, sizeof(ssid), enc);
        enc[0] = 0;
        if (httpd_query_key_value(query, "pass", enc, sizeof(enc)) == ESP_OK) url_decode(pass, sizeof(pass), enc);
        ok = wifi_cfg_save(ssid, pass);
    }
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    if (ok) {
        ESP_LOGI(TAG, "wifi salvat: ssid=%s", ssid);
        httpd_resp_sendstr(req, "<html><body style='background:#111;color:#eee;font-family:sans-serif;padding:20px'>"
                                "<h3>Salvat! Se restarteaza si se conecteaza...</h3></body></html>");
        wifi_cfg_reboot_later();
    } else {
        httpd_resp_sendstr(req, "<html><body style='background:#111;color:#eee;font-family:sans-serif;padding:20px'>"
                                "<h3>Eroare: SSID gol sau prea lung.</h3><a style='color:#38bdf8' href='/'>Inapoi</a></body></html>");
    }
    return ESP_OK;
}

void wifi_cfg_start_http(void)
{
    if (s_srv) return;
    httpd_config_t cfg = HTTPD_DEFAULT_CONFIG();
    cfg.lru_purge_enable = true;
    cfg.stack_size = 6144;
    if (httpd_start(&s_srv, &cfg) != ESP_OK) {
        ESP_LOGW(TAG, "httpd start fail");
        s_srv = NULL;
        return;
    }
    httpd_uri_t u1 = { .uri = "/", .method = HTTP_GET, .handler = http_root };
    httpd_uri_t u2 = { .uri = "/save", .method = HTTP_GET, .handler = http_save };
    httpd_register_uri_handler(s_srv, &u1);
    httpd_register_uri_handler(s_srv, &u2);
    ESP_LOGI(TAG, "portal pe http://192.168.4.1");
}

