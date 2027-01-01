// Configurare WiFi (SSID/parola) + setari in NVS + portal web pe SoftAP 192.168.4.1
// API pentru Bridge (legat la AP-ul SMEG-MODEM): /api/status, /api/settings, POST /api/ota
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include <ctype.h>
#include <stdarg.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_err.h"
#include "esp_system.h"
#include "esp_wifi.h"
#include "esp_netif.h"
#include "esp_http_server.h"
#include "nvs.h"
#include "sdkconfig.h"
#include "wifi_cfg.h"
#include "fw_ver.h"
#include "ota.h"
#include "ppp_srv.h"
#include "ble_srv.h"
#include "modlog.h"
#include "web_page.h"
#include "esp_heap_caps.h"
#include "esp_timer.h"
#include "eem.h"
#include "esp_vfs_fat.h"
#include <dirent.h>
#include <sys/stat.h>
#include <unistd.h>
#include <errno.h>

int smeg_usb_connected(void);

static const char *TAG = "wificfg";
static const char *NS_WIFI = "smegwifi";
static const char *NS_CFG = "smegcfg";
static httpd_handle_t s_srv;
static int s_timeout_cache = -1;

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
    if (nvs_open(NS_WIFI, NVS_READONLY, &h) != ESP_OK) return false;
    bool ok = cfg_nvs_get(h, "ssid", ssid, ssid_sz);
    cfg_nvs_get(h, "pass", pass, pass_sz);
    nvs_close(h);
    return ok && ssid[0] != 0;
}

bool wifi_cfg_save(const char *ssid, const char *pass)
{
    if (!ssid || !ssid[0] || strlen(ssid) >= 32 || (pass && strlen(pass) >= 64)) return false;
    nvs_handle_t h;
    if (nvs_open(NS_WIFI, NVS_READWRITE, &h) != ESP_OK) return false;
    esp_err_t e = nvs_set_str(h, "ssid", ssid);
    if (e == ESP_OK) e = nvs_set_str(h, "pass", pass ? pass : "");
    if (e == ESP_OK) e = nvs_commit(h);
    nvs_close(h);
    return e == ESP_OK;
}

void wifi_cfg_clear(void)
{
    nvs_handle_t h;
    if (nvs_open(NS_WIFI, NVS_READWRITE, &h) == ESP_OK) {
        nvs_erase_all(h);
        nvs_commit(h);
        nvs_close(h);
    }
}

int wifi_cfg_screen_timeout(void)
{
    if (s_timeout_cache > 0) return s_timeout_cache;
    int def = CONFIG_SMEG_SCREEN_TIMEOUT_S;
    nvs_handle_t h;
    if (nvs_open(NS_CFG, NVS_READONLY, &h) == ESP_OK) {
        int32_t v = def;
        if (nvs_get_i32(h, "timeout", &v) == ESP_OK && v >= 5 && v <= 3600) def = (int)v;
        nvs_close(h);
    }
    s_timeout_cache = def;
    return def;
}

bool wifi_cfg_set_screen_timeout(int sec)
{
    if (sec < 5 || sec > 3600) return false;
    nvs_handle_t h;
    if (nvs_open(NS_CFG, NVS_READWRITE, &h) != ESP_OK) return false;
    esp_err_t e = nvs_set_i32(h, "timeout", sec);
    if (e == ESP_OK) e = nvs_commit(h);
    nvs_close(h);
    if (e == ESP_OK) s_timeout_cache = sec;
    return e == ESP_OK;
}

bool wifi_cfg_get_bridge_host(char *out, size_t sz)
{
    if (out && sz) out[0] = 0;
    nvs_handle_t h;
    if (nvs_open(NS_CFG, NVS_READONLY, &h) != ESP_OK) return false;
    bool ok = cfg_nvs_get(h, "bridge", out, sz);
    nvs_close(h);
    return ok && out[0] != 0;
}

bool wifi_cfg_set_bridge_host(const char *host)
{
    nvs_handle_t h;
    if (nvs_open(NS_CFG, NVS_READWRITE, &h) != ESP_OK) return false;
    esp_err_t e;
    if (!host || !host[0]) {
        e = nvs_erase_key(h, "bridge");
        if (e == ESP_ERR_NVS_NOT_FOUND) e = ESP_OK;
    } else {
        e = nvs_set_str(h, "bridge", host);
    }
    if (e == ESP_OK) e = nvs_commit(h);
    nvs_close(h);
    return e == ESP_OK;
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

static void jesc(char *dst, size_t dst_sz, const char *src)
{
    size_t o = 0;
    if (!dst || !dst_sz) return;
    for (; src && *src && o + 2 < dst_sz; src++) {
        unsigned char c = (unsigned char)*src;
        if (c == '"' || c == '\\') {
            if (o + 3 >= dst_sz) break;
            dst[o++] = '\\';
            dst[o++] = (char)c;
        } else if (c >= 32) {
            dst[o++] = (char)c;
        }
    }
    dst[o] = 0;
}

static void hdr_cors(httpd_req_t *req)
{
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
}

static bool get_param(httpd_req_t *req, const char *key, char *out, size_t outsz)
{
    size_t ql = httpd_req_get_url_query_len(req) + 1;
    if (ql <= 1 || ql > 512) return false;
    char q[512];
    if (httpd_req_get_url_query_str(req, q, ql) != ESP_OK) return false;
    char val[256];
    if (httpd_query_key_value(q, key, val, sizeof val) != ESP_OK) return false;
    url_decode(out, outsz, val);
    return true;
}

static esp_err_t http_root(httpd_req_t *req)
{
    smeg_crumb("h_root");
    ESP_LOGI(TAG, "HTTP80 /");
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_send(req, WEB_UI_HTML, HTTPD_RESP_USE_STRLEN);
}

static void apply_settings(httpd_req_t *req, bool *wifi_changed, bool *any)
{
    char ssid[64], pass[96], buf[64];
    if (wifi_changed) *wifi_changed = false;
    if (any) *any = false;
    if (get_param(req, "reset", buf, sizeof buf) && strcmp(buf, "1") == 0) {
        wifi_cfg_clear();
        if (wifi_changed) *wifi_changed = true;
        if (any) *any = true;
        return;
    }
    if (get_param(req, "ssid", ssid, sizeof ssid) && ssid[0]) {
        if (!get_param(req, "pass", pass, sizeof pass)) pass[0] = 0;
        if (wifi_cfg_save(ssid, pass)) {
            if (wifi_changed) *wifi_changed = true;
            if (any) *any = true;
        }
    }
    if (get_param(req, "timeout", buf, sizeof buf) && buf[0]) {
        int t = atoi(buf);
        if (wifi_cfg_set_screen_timeout(t)) { if (any) *any = true; }
    }
    if (get_param(req, "bridge", buf, sizeof buf)) {
        if (wifi_cfg_set_bridge_host(buf)) { if (any) *any = true; }
    }
}

static esp_err_t http_save(httpd_req_t *req)
{
    smeg_crumb("h_save");
    ESP_LOGI(TAG, "HTTP80 /save");
    bool wifi_changed = false, any = false;
    apply_settings(req, &wifi_changed, &any);
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    if (any) {
        httpd_resp_sendstr(req, "<html><body style='background:#111;color:#eee;font-family:sans-serif;padding:20px'>"
                                "<h3>Salvat!</h3></body></html>");
        if (wifi_changed) wifi_cfg_reboot_later();
    } else {
        httpd_resp_sendstr(req, "<html><body style='background:#111;color:#eee;font-family:sans-serif;padding:20px'>"
                                "<h3>Nimic de salvat (SSID gol sau valori invalide).</h3>"
                                "<a style='color:#38bdf8' href='/'>Inapoi</a></body></html>");
    }
    return ESP_OK;
}

static void build_status_json(char *js, size_t jsz)
{
    char ssid[40] = {0}, pass[72] = {0}, ssid_j[80], ota_s[64], bridge[64] = {0};
    wifi_cfg_load(ssid, sizeof ssid, pass, sizeof pass);
    char ip[16] = {0}, gw[16] = {0};
    bool sta_ok = false;
    esp_netif_t *sta = esp_netif_get_handle_from_ifkey("WIFI_STA_DEF");
    esp_netif_ip_info_t ipi;
    if (sta && esp_netif_get_ip_info(sta, &ipi) == ESP_OK && ipi.ip.addr != 0) {
        sta_ok = true;
        snprintf(ip, sizeof ip, IPSTR, IP2STR(&ipi.ip));
        snprintf(gw, sizeof gw, IPSTR, IP2STR(&ipi.gw));
    }
    if (!wifi_cfg_get_bridge_host(bridge, sizeof bridge)) {
        if (sta_ok) strncpy(bridge, gw, sizeof bridge - 1);
        else if (CONFIG_SMEG_BRIDGE_HOST[0]) strncpy(bridge, CONFIG_SMEG_BRIDGE_HOST, sizeof bridge - 1);
    }
    bridge[sizeof bridge - 1] = 0;
    ota_get_status(ota_s, sizeof ota_s);
    jesc(ssid_j, sizeof ssid_j, ssid);
    int ppp = ppp_srv_running() ? 1 : 0;
    int usb = smeg_usb_connected() ? 1 : 0;
    int rssi = 0, ch = 0;
    if (sta_ok) {
        wifi_ap_record_t apinfo;
        if (esp_wifi_sta_get_ap_info(&apinfo) == ESP_OK) { rssi = apinfo.rssi; ch = apinfo.primary; }
    }
    int msc_open = 0, sd_ok = 0, sd_err = 0; unsigned msc_cmds = 0;
    eem_diag_get(&msc_open, &msc_cmds, &sd_ok, &sd_err);
    snprintf(js, jsz,
             "{\"fw\":%d,\"fw_str\":\"%s\",\"build\":\"%s %s\",\"ap\":\"%s\",\"ap_ip\":\"192.168.4.1\","
             "\"sta\":%s,\"ssid\":\"%s\",\"ip\":\"%s\",\"gw\":\"%s\",\"bridge\":\"%s\","
             "\"rssi\":%d,\"ch\":%d,\"ppp\":%d,\"usb\":%d,\"timeout\":%d,"
             "\"ble\":%d,\"ble_count\":%u,\"uptime_s\":%u,\"heap\":%u,\"minheap\":%u,\"logon\":%d,\"ota\":\"%s\","
             "\"rst\":\"%s\",\"last\":\"%s\",\"wifi_on\":%d,"
             "\"msc\":%d,\"mcmd\":%u,\"sd\":%d,\"sderr\":%d,"
             "\"doff\":%d,\"autoscr\":%d,\"scrstate\":%d,\"lcd\":[",
             SMEG_FW_VERSION, SMEG_FW_VERSION_STR, __DATE__, __TIME__, SMEG_AP_SSID,
             sta_ok ? "true" : "false", ssid_j, ip, gw, bridge,
             rssi, ch, ppp, usb, wifi_cfg_screen_timeout(), ble_srv_connected() ? 1 : 0,
             (unsigned)ble_srv_count(), (unsigned)(esp_timer_get_time() / 1000000),
             (unsigned)esp_get_free_heap_size(), (unsigned)esp_get_minimum_free_heap_size(),
             modlog_enabled() ? 1 : 0, ota_s,
             smeg_reset_str(), smeg_prev_crumb(), smeg_wifi_is_on(),
             msc_open, msc_cmds, sd_ok, sd_err, smeg_display_is_off() ? 1 : 0,
             eem_auto_screen(), eem_screen_state());
    char lt[48], ls[6][96], je[220];
    smeg_screen_compose(lt, sizeof lt, ls);
    size_t used = strlen(js);
    jesc(je, sizeof je, lt);
    snprintf(js + used, jsz - used, "\"%s\"", je);
    for (int i = 0; i < 6; i++) {
        used = strlen(js);
        jesc(je, sizeof je, ls[i]);
        snprintf(js + used, jsz - used, ",\"%s\"", je);
    }
    used = strlen(js);
    snprintf(js + used, jsz - used, "]}");
}

static esp_err_t http_status(httpd_req_t *req)
{
    smeg_crumb("h_status");
    char js[2048];
    build_status_json(js, sizeof js);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, js);
}

static esp_err_t http_settings(httpd_req_t *req)
{
    smeg_crumb("h_set");
    ESP_LOGI(TAG, "HTTP80 /api/settings");
    char ssid[40] = {0}, pass[72] = {0}, bridge[64] = {0}, js[768], ssid_j[80], bridge_j[140];
    bool wifi_changed = false, any = false;
    apply_settings(req, &wifi_changed, &any);
    if (any) {
        char resp[128];
        snprintf(resp, sizeof resp, "{\"ok\":true,\"reboot\":%s}", wifi_changed ? "true" : "false");
        httpd_resp_set_type(req, "application/json; charset=utf-8");
        httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
        httpd_resp_sendstr(req, resp);
        if (wifi_changed) wifi_cfg_reboot_later();
        return ESP_OK;
    }
    wifi_cfg_load(ssid, sizeof ssid, pass, sizeof pass);
    wifi_cfg_get_bridge_host(bridge, sizeof bridge);
    jesc(ssid_j, sizeof ssid_j, ssid);
    jesc(bridge_j, sizeof bridge_j, bridge);
    snprintf(js, sizeof js,
             "{\"ok\":true,\"fw\":%d,\"fw_str\":\"%s\",\"wifi_ssid\":\"%s\",\"wifi_has_pass\":%s,"
             "\"bridge_host\":\"%s\",\"timeout\":%d,\"ap\":\"%s\",\"ap_pass\":\"%s\"}",
             SMEG_FW_VERSION, SMEG_FW_VERSION_STR, ssid_j, pass[0] ? "true" : "false",
             bridge_j, wifi_cfg_screen_timeout(), SMEG_AP_SSID, SMEG_AP_PASS);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, js);
}

static esp_err_t http_phone(httpd_req_t *req)
{
    smeg_crumb("h_phone");
    char *data = malloc(8704);
    if (!data) {
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "no mem");
    }
    size_t n = ble_srv_get_public(data, 8192);
    char *out = malloc(8704 + 256);
    if (!out) {
        free(data);
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "no mem");
    }
    const char *payload = "null";
    if (n > 0 && data[0] == '{') payload = data;
    int len = snprintf(out, 8704 + 256,
                       "{\"ble\":%d,\"count\":%u,\"age_ms\":%u,\"data\":%s}",
                       ble_srv_connected() ? 1 : 0, (unsigned)ble_srv_count(),
                       (unsigned)ble_srv_age_ms(), payload);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    esp_err_t r = httpd_resp_send(req, out, len);
    free(out);
    free(data);
    return r;
}

static void json_app(char *buf, size_t sz, size_t *len, const char *fmt, ...)
{
    if (*len + 1 >= sz) return;
    va_list ap;
    va_start(ap, fmt);
    int n = vsnprintf(buf + *len, sz - *len, fmt, ap);
    va_end(ap);
    if (n > 0) {
        if ((size_t)n >= sz - *len) *len = sz - 1;
        else *len += (size_t)n;
    }
}

static esp_err_t http_scan(httpd_req_t *req)
{
    smeg_crumb("h_scan");
    ESP_LOGI(TAG, "HTTP80 /api/scan");
    wifi_scan_config_t sc = {0};
    sc.show_hidden = 0;
    esp_err_t e = esp_wifi_scan_start(&sc, true);
    if (e != ESP_OK) {
        char err[96];
        snprintf(err, sizeof err, "{\"ok\":false,\"err\":\"scan %d\",\"items\":[]}", (int)e);
        httpd_resp_set_type(req, "application/json; charset=utf-8");
        hdr_cors(req);
        return httpd_resp_sendstr(req, err);
    }
    uint16_t num = 0;
    esp_wifi_scan_get_ap_num(&num);
    if (num > 20) num = 20;
    wifi_ap_record_t *recs = calloc(num ? num : 1, sizeof(wifi_ap_record_t));
    if (!recs) {
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "{\"ok\":false,\"items\":[]}");
    }
    uint16_t got = num;
    if (num > 0) esp_wifi_scan_get_ap_records(&got, recs);
    // sortare descrescatoare dupa RSSI
    for (uint16_t i = 0; i < got; i++) {
        for (uint16_t j = i + 1; j < got; j++) {
            if (recs[j].rssi > recs[i].rssi) {
                wifi_ap_record_t t = recs[i]; recs[i] = recs[j]; recs[j] = t;
            }
        }
    }
    char *out = malloc(6144);
    if (!out) { free(recs); httpd_resp_set_status(req, "500 Internal Server Error"); return httpd_resp_sendstr(req, "no mem"); }
    size_t len = 0;
    json_app(out, 6144, &len, "{\"ok\":true,\"items\":[");
    int added = 0;
    for (uint16_t i = 0; i < got && added < 15; i++) {
        char ssid_j[100];
        jesc(ssid_j, sizeof ssid_j, (const char *)recs[i].ssid);
        json_app(out, 6144, &len, "%s{\"ssid\":\"%s\",\"rssi\":%d,\"ch\":%d,\"auth\":%d}",
                 added ? "," : "", ssid_j, recs[i].rssi, recs[i].primary,
                 (int)recs[i].authmode);
        added++;
    }
    json_app(out, 6144, &len, "]}");
    free(recs);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    hdr_cors(req);
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    esp_err_t r = httpd_resp_send(req, out, len);
    free(out);
    return r;
}

static esp_err_t http_logs(httpd_req_t *req)
{
    smeg_crumb("h_logs");
    // /api/logs?on=1 / ?on=0: porneste/opreste capturarea logurilor in RAM (doar sesiunea curenta; la reboot e oprit)
    char onb[8];
    if (get_param(req, "on", onb, sizeof onb) && onb[0]) {
        modlog_set_enabled(onb[0] == '1');
        char js[96];
        snprintf(js, sizeof js, "{\"ok\":true,\"on\":%d,\"heap\":%u}",
                 modlog_enabled() ? 1 : 0, (unsigned)esp_get_free_heap_size());
        httpd_resp_set_type(req, "application/json; charset=utf-8");
        hdr_cors(req);
        httpd_resp_set_hdr(req, "Cache-Control", "no-store");
        return httpd_resp_sendstr(req, js);
    }
    httpd_resp_set_type(req, "text/plain; charset=utf-8");
    hdr_cors(req);
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    // trimitem inelul pe bucati (buffer pe stiva), fara malloc mare: heap-ul e la limita
    char buf[2048];
    modlog_win_t win;
    modlog_win(&win);
    int cur = 0;
    size_t n;
    while ((n = modlog_read(&win, &cur, buf, sizeof buf)) > 0) {
        if (httpd_resp_send_chunk(req, buf, n) != ESP_OK) break;
    }
    return httpd_resp_send_chunk(req, NULL, 0);
}


// ---------------- fisiere pe card SD (prin WiFi AP) ----------------
static bool sd_safe_name(const char *in, char *out, size_t outsz)
{
    if (!in || !in[0]) return false;
    size_t o = 0;
    for (const unsigned char *p = (const unsigned char *)in; *p; p++) {
        unsigned char c = *p;
        if (c < 0x20 || c == 0x7f) continue;
        if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') continue;
        if (o + 1 >= outsz) return false;
        out[o++] = (char)c;
    }
    out[o] = 0;
    if (o == 0) return false;
    if (strcmp(out, ".") == 0 || strcmp(out, "..") == 0) return false;
    return true;
}

static bool sd_safe_dir(const char *in, char *out, size_t outsz)
{
    if (!in || !in[0]) { out[0] = 0; return true; }
    size_t o = 0;
    const char *p = in;
    while (*p == '/') p++;
    while (*p) {
        const char *e = strchr(p, '/');
        size_t l = e ? (size_t)(e - p) : strlen(p);
        if (l == 0) { if (e) { p = e + 1; continue; } break; }
        if (l > 48) return false;
        if ((l == 1 && p[0] == '.') || (l == 2 && p[0] == '.' && p[1] == '.')) return false;
        for (size_t i = 0; i < l; i++) {
            unsigned char c = (unsigned char)p[i];
            if (c < 0x20 || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') return false;
        }
        if (o && o + 1 < outsz) out[o++] = '/';
        if (o + l >= outsz) return false;
        memcpy(out + o, p, l); o += l;
        if (!e) break;
        p = e + 1;
    }
    out[o] = 0;
    return true;
}

static bool sd_mkdirs_locked(const char *rel)
{
    if (!rel || !rel[0]) return true;
    char path[160] = "/sdcard";
    const char *p = rel;
    while (*p) {
        const char *e = strchr(p, '/');
        size_t l = e ? (size_t)(e - p) : strlen(p);
        if (l == 0) { if (e) { p = e + 1; continue; } break; }
        if (strlen(path) + 1 + l >= sizeof path) return false;
        strcat(path, "/");
        strncat(path, p, l);
        struct stat st;
        if (stat(path, &st) != 0) {
            if (mkdir(path, 0777) != 0 && errno != EEXIST) return false;
        }
        if (!e) break;
        p = e + 1;
    }
    return true;
}

static esp_err_t http_upload(httpd_req_t *req)
{
    smeg_crumb("h_upload");
    if (req->method != HTTP_POST) {
        httpd_resp_set_status(req, "405 Method Not Allowed");
        return httpd_resp_sendstr(req, "POST only");
    }
    char qname[180] = "", qdir[120] = "", name[160] = "", sdir[120] = "", path[320];
    if (!get_param(req, "name", qname, sizeof qname) || !sd_safe_name(qname, name, sizeof name)) {
        httpd_resp_set_status(req, "400 Bad Request");
        return httpd_resp_sendstr(req, "nume invalid");
    }
    if (!get_param(req, "dir", qdir, sizeof qdir)) qdir[0] = 0;
    if (!sd_safe_dir(qdir, sdir, sizeof sdir)) {
        httpd_resp_set_status(req, "400 Bad Request");
        return httpd_resp_sendstr(req, "folder invalid");
    }
    if (req->content_len <= 0) {
        httpd_resp_set_status(req, "400 Bad Request");
        return httpd_resp_sendstr(req, "fisier gol");
    }
    snprintf(path, sizeof path, "/sdcard/%s%s%s", sdir[0] ? sdir : "", sdir[0] ? "/" : "", name);
    ESP_LOGI(TAG, "HTTP80 /api/upload %s len=%d", path, req->content_len);

    eem_sd_lock();
    bool ready = eem_sd_ensure_locked();
    if (ready && sdir[0]) ready = sd_mkdirs_locked(sdir);
    FILE *f = ready ? fopen(path, "wb") : NULL;
    eem_sd_unlock();
    if (!f) {
        ESP_LOGE(TAG, "upload: nu pot deschide %s (card?)", path);
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "{\"ok\":false,\"err\":\"card\"}");
    }
    uint8_t *buf = malloc(4096);
    if (!buf) { eem_sd_lock(); fclose(f); eem_sd_unlock(); httpd_resp_set_status(req, "500 Internal Server Error"); return httpd_resp_sendstr(req, "no mem"); }
    int remaining = (int)req->content_len;
    int written = 0;
    bool ok = true;
    while (remaining > 0) {
        int to_read = remaining > 4096 ? 4096 : remaining;
        int r = httpd_req_recv(req, (char *)buf, to_read);
        if (r == HTTPD_SOCK_ERR_TIMEOUT) continue;
        if (r <= 0) { ok = false; break; }
        eem_sd_lock();
        size_t w = fwrite(buf, 1, (size_t)r, f);
        eem_sd_unlock();
        if (w != (size_t)r) { ok = false; break; }
        written += r;
        remaining -= r;
    }
    free(buf);
    eem_sd_lock();
    if (fflush(f) != 0) ok = false;
    if (fclose(f) != 0) ok = false;
    eem_sd_unlock();
    if (!ok || written != (int)req->content_len) {
        ESP_LOGE(TAG, "upload fail %s written=%d/%d", path, written, (int)req->content_len);
        unlink(path);
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "{\"ok\":false,\"err\":\"write\"}");
    }
    ESP_LOGI(TAG, "upload OK %s (%d B) heap=%u", path, written, (unsigned)esp_get_free_heap_size());
    char out[320];
    char name_j[220];
    jesc(name_j, sizeof name_j, name);
    snprintf(out, sizeof out, "{\"ok\":true,\"name\":\"%s\",\"size\":%d}", name_j, written);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    return httpd_resp_sendstr(req, out);
}

static esp_err_t http_files(httpd_req_t *req)
{
    smeg_crumb("h_files");
    char qdir[120] = "", sdir[120] = "", path[180];
    if (!get_param(req, "dir", qdir, sizeof qdir)) qdir[0] = 0;
    if (!sd_safe_dir(qdir, sdir, sizeof sdir)) {
        httpd_resp_set_status(req, "400 Bad Request");
        return httpd_resp_sendstr(req, "{\"ok\":false,\"err\":\"dir\"}");
    }
    snprintf(path, sizeof path, "/sdcard%s%s", sdir[0] ? "/" : "", sdir);
    eem_sd_lock();
    bool ready = eem_sd_ensure_locked();
    DIR *d = ready ? opendir(path) : NULL;
    eem_sd_unlock();
    if (!d) {
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "{\"ok\":false,\"err\":\"open\"}");
    }
    // JSON trimis pe bucati (buffer pe stiva), fara malloc mare: heap-ul e la limita dupa mount-ul FATFS
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    char buf[512];
    int len = snprintf(buf, sizeof buf, "{\"ok\":true,\"dir\":\"%s\",\"items\":[", sdir);
    esp_err_t r = httpd_resp_send_chunk(req, buf, len);
    int n = 0;
    struct dirent *de;
    while (r == ESP_OK && (de = readdir(d)) != NULL && n < 60) {
        if (strcmp(de->d_name, ".") == 0 || strcmp(de->d_name, "..") == 0) continue;
        char full[600]; struct stat st;
        snprintf(full, sizeof full, "%s/%s", path, de->d_name);
        eem_sd_lock(); int sr = stat(full, &st); eem_sd_unlock();
        long long sz = sr == 0 ? (long long)st.st_size : -1;
        int isdir = sr == 0 && S_ISDIR(st.st_mode);
        char nj[220]; jesc(nj, sizeof nj, de->d_name);
        len = snprintf(buf, sizeof buf, "%s{\"name\":\"%s\",\"size\":%lld,\"dir\":%d}", n ? "," : "", nj, sz, isdir);
        if (len >= (int)sizeof buf) len = (int)sizeof buf - 1;
        r = httpd_resp_send_chunk(req, buf, len);
        n++;
    }
    closedir(d);
    if (r == ESP_OK) r = httpd_resp_send_chunk(req, "]}", 2);
    if (r == ESP_OK) r = httpd_resp_send_chunk(req, NULL, 0);
    return r;
}

static esp_err_t http_sd_reload(httpd_req_t *req)
{
    smeg_crumb("h_sdrld");
    ESP_LOGI(TAG, "HTTP80 /api/sd_reload");
    bool ok = eem_sd_reload();
    uint64_t total = 0, freeb = 0;
    if (ok) esp_vfs_fat_info("/sdcard", &total, &freeb);
    int opened = 0, sd_ok = 0, sd_err = 0;
    unsigned cmds = 0;
    eem_diag_get(&opened, &cmds, &sd_ok, &sd_err);
    ESP_LOGI(TAG, "sd_reload ok=%d total=%llu free=%llu", (int)ok,
             (unsigned long long)total, (unsigned long long)freeb);
    char js[192];
    snprintf(js, sizeof js,
             "{\"ok\":%s,\"sd\":%d,\"err\":%d,\"total\":%llu,\"free\":%llu}",
             ok ? "true" : "false", sd_ok, sd_err,
             (unsigned long long)total, (unsigned long long)freeb);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    hdr_cors(req);
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, js);
}

static esp_err_t http_screen(httpd_req_t *req)
{
    smeg_crumb("h_screen");
    ESP_LOGI(TAG, "HTTP80 /api/screen");
    char buf[16];
    bool test = false;
    if (get_param(req, "test", buf, sizeof buf) && buf[0] == '1') {
        eem_screen_test_request();
        test = true;
    }
    uint32_t rx = 0, tx = 0, echo = 0, http = 0;
    eem_stats(&rx, &tx, &echo, &http);
    char js[256];
    snprintf(js, sizeof js,
             "{\"ok\":true,\"test\":%s,\"auto\":%d,\"state\":%d,\"tries\":%u,"
             "\"kim\":\"0x%08x\",\"http\":%u}",
             test ? "true" : "false", eem_auto_screen(), eem_screen_state(),
             eem_screen_tries(), eem_screen_kim(), (unsigned)http);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, js);
}

static esp_err_t http_display(httpd_req_t *req)
{
    smeg_crumb("h_disp");
    ESP_LOGI(TAG, "HTTP80 /api/display");
    char buf[16];
    bool off = smeg_display_is_off();
    if (get_param(req, "off", buf, sizeof buf) && buf[0]) {
        bool want_off = (buf[0] == '1');
        if (want_off != off) smeg_display_set_off(want_off);
        off = smeg_display_is_off();
    }
    char resp[64];
    snprintf(resp, sizeof resp, "{\"ok\":true,\"doff\":%d}", off ? 1 : 0);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, resp);
}

static esp_err_t http_ble_reset(httpd_req_t *req)
{
    smeg_crumb("h_blerst");
    ESP_LOGI(TAG, "HTTP80 /api/ble_reset");
    ble_srv_reset_bonds();
    const char *js = "{\"ok\":true}";
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    hdr_cors(req);
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_sendstr(req, js);
}

static esp_err_t http_ota(httpd_req_t *req)
{
    smeg_crumb("h_ota");
    ESP_LOGI(TAG, "HTTP80 /api/ota len=%d", req->content_len);
    if (req->method != HTTP_POST) {
        httpd_resp_set_status(req, "405 Method Not Allowed");
        return httpd_resp_sendstr(req, "POST only");
    }
    if (req->content_len < 1024) {
        httpd_resp_set_status(req, "400 Bad Request");
        return httpd_resp_sendstr(req, "too small");
    }
    if (!ota_ap_begin(req->content_len)) {
        httpd_resp_set_status(req, "409 Conflict");
        return httpd_resp_sendstr(req, "ota busy");
    }
    uint8_t *buf = malloc(4096);
    if (!buf) {
        ota_ap_abort();
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "no mem");
    }
    int remaining = (int)req->content_len;
    bool ok = true;
    while (remaining > 0) {
        int to_read = remaining > 4096 ? 4096 : remaining;
        int r = httpd_req_recv(req, (char *)buf, to_read);
        if (r == HTTPD_SOCK_ERR_TIMEOUT) continue;
        if (r <= 0) { ok = false; break; }
        if (!ota_ap_write(buf, r)) { ok = false; break; }
        remaining -= r;
    }
    free(buf);
    if (!ok || !ota_ap_finish()) {
        ota_ap_abort();
        httpd_resp_set_status(req, "500 Internal Server Error");
        return httpd_resp_sendstr(req, "ota failed");
    }
    ESP_LOGI(TAG, "OTA AP OK (%u bytes)", (unsigned)req->content_len);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_sendstr(req, "{\"ok\":true,\"reboot\":true}");
    wifi_cfg_reboot_later();
    return ESP_OK;
}

static esp_err_t http_notfound(httpd_req_t *req)
{
    smeg_crumb("h_404");
    ESP_LOGI(TAG, "HTTP80 %s (404)", req->uri);
    httpd_resp_set_status(req, "404 Not Found");
    httpd_resp_set_type(req, "text/plain");
    return httpd_resp_sendstr(req, "nu");
}

void wifi_cfg_start_http(void)
{
    if (s_srv) return;
    httpd_config_t cfg = HTTPD_DEFAULT_CONFIG();
    cfg.lru_purge_enable = true;
    cfg.stack_size = 8192;
    cfg.max_open_sockets = 4;
    cfg.max_uri_handlers = 18;
    cfg.uri_match_fn = httpd_uri_match_wildcard;
    if (httpd_start(&s_srv, &cfg) != ESP_OK) {
        ESP_LOGW(TAG, "httpd start fail");
        s_srv = NULL;
        return;
    }
    httpd_uri_t u1 = { .uri = "/", .method = HTTP_GET, .handler = http_root };
    httpd_uri_t u2 = { .uri = "/save", .method = HTTP_GET, .handler = http_save };
    httpd_uri_t u3 = { .uri = "/api/status", .method = HTTP_GET, .handler = http_status };
    httpd_uri_t u4 = { .uri = "/api/settings", .method = HTTP_GET, .handler = http_settings };
    httpd_uri_t u5 = { .uri = "/api/ota", .method = HTTP_POST, .handler = http_ota };
    httpd_uri_t u6 = { .uri = "/api/phone", .method = HTTP_GET, .handler = http_phone };
    httpd_uri_t u7 = { .uri = "/api/scan", .method = HTTP_GET, .handler = http_scan };
    httpd_uri_t u8 = { .uri = "/api/logs", .method = HTTP_GET, .handler = http_logs };
    httpd_uri_t u10 = { .uri = "/api/upload", .method = HTTP_POST, .handler = http_upload };
    httpd_uri_t u11 = { .uri = "/api/files", .method = HTTP_GET, .handler = http_files };
    httpd_uri_t u12 = { .uri = "/api/display", .method = HTTP_GET, .handler = http_display };
    httpd_uri_t u13 = { .uri = "/api/screen", .method = HTTP_GET, .handler = http_screen };
    httpd_uri_t u14 = { .uri = "/api/ble_reset", .method = HTTP_GET, .handler = http_ble_reset };
    httpd_uri_t u15 = { .uri = "/api/sd_reload", .method = HTTP_GET, .handler = http_sd_reload };
    httpd_uri_t u9 = { .uri = "/*", .method = HTTP_GET, .handler = http_notfound };
    httpd_register_uri_handler(s_srv, &u1);
    httpd_register_uri_handler(s_srv, &u2);
    httpd_register_uri_handler(s_srv, &u3);
    httpd_register_uri_handler(s_srv, &u4);
    httpd_register_uri_handler(s_srv, &u5);
    httpd_register_uri_handler(s_srv, &u6);
    httpd_register_uri_handler(s_srv, &u7);
    httpd_register_uri_handler(s_srv, &u8);
    httpd_register_uri_handler(s_srv, &u10);
    httpd_register_uri_handler(s_srv, &u11);
    httpd_register_uri_handler(s_srv, &u12);
    httpd_register_uri_handler(s_srv, &u13);
    httpd_register_uri_handler(s_srv, &u14);
    httpd_register_uri_handler(s_srv, &u15);
    httpd_register_uri_handler(s_srv, &u9);
    ESP_LOGI(TAG, "portal pe http://192.168.4.1");
}
