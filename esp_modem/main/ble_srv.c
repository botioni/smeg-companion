// BLE GATT server (NimBLE) pentru Bridge: primeste JSON de la telefon si il pune in cache.
// Serviciu 6e400001-... ; RX (write) = 6e400002-... ; TX (notify/read) = 6e400003-...
#include "cJSON.h"
#include <string.h>
#include <stdio.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_timer.h"
#include "nimble/nimble_port.h"
#include "nimble/nimble_port_freertos.h"
#include "host/ble_hs.h"
#include "host/ble_uuid.h"
#include "host/ble_gap.h"
#include "host/ble_gatt.h"
#include "host/ble_att.h"
#include "host/util/util.h"
#include "services/gap/ble_svc_gap.h"
#include "services/gatt/ble_svc_gatt.h"
#include "host/ble_sm.h"
#include "host/ble_store.h"
#include "store/config/ble_store_config.h"
void ble_store_config_init(void);
#include "ble_srv.h"
#include "wifi_cfg.h"
#include "eem.h"

static const char *TAG = "blesrv";
#define DEVICE_NAME "SMEG-BRIDGE"
// cheia trimisa de APK in fiecare linie BLE (JSON); fara ea ESP-ul ignora linia
#define BLE_TOKEN "smeg-ble-7c1d9a42e6b8"
#define RX_BUF_MAX 8192
// s_rx_buf tine doar o linie BLE: JSON principal (~2 KB) sau {"nfull":...} (max 5200 + antet)
// -> 5632 in loc de 8192 (s_latest ramane 8192: 2800 principal + 5392 nfull)
#define RX_LINE_MAX 5632

static const ble_uuid128_t s_svc_uuid = BLE_UUID128_INIT(
    0x9e, 0xca, 0xdc, 0x24, 0x0e, 0xe5, 0xa9, 0xe0,
    0x93, 0xf3, 0xa3, 0xb5, 0x01, 0x00, 0x40, 0x6e);
static const ble_uuid128_t s_rx_uuid = BLE_UUID128_INIT(
    0x9e, 0xca, 0xdc, 0x24, 0x0e, 0xe5, 0xa9, 0xe0,
    0x93, 0xf3, 0xa3, 0xb5, 0x02, 0x00, 0x40, 0x6e);
static const ble_uuid128_t s_tx_uuid = BLE_UUID128_INIT(
    0x9e, 0xca, 0xdc, 0x24, 0x0e, 0xe5, 0xa9, 0xe0,
    0x93, 0xf3, 0xa3, 0xb5, 0x03, 0x00, 0x40, 0x6e);

static uint16_t s_tx_val_handle;
static uint16_t s_conn_handle = BLE_HS_CONN_HANDLE_NONE;
static volatile bool s_notify_enabled;
static uint8_t s_own_addr_type;

static portMUX_TYPE s_mux = portMUX_INITIALIZER_UNLOCKED;
static char s_rx_buf[RX_LINE_MAX];
static size_t s_rx_len;
// JSON-ul principal (battery/notif/list 5/cmds) ~1.5 KB; restul din s_latest e pentru nfull
// (Bridge trimite pana la ~5 KB notificari complete; inainte 4200 lasa doar 3992 B => trunchiere)
#define LATEST_MAIN_MAX 2800
static char s_latest[RX_BUF_MAX];
static size_t s_latest_len;
static size_t s_nf_len;
static volatile uint32_t s_nf_ver;
static int s_last_src_seq = -1;
static int s_last_asrc_seq = -1;
static int s_last_scr_seq = -1;
static volatile uint32_t s_count;
static volatile int64_t s_last_us;
static volatile bool s_has_data;

// cJSON e recursiv: un JSON foarte imbricat ar depasi stiva (datele reale au 4 niveluri)
static bool depth_ok(const char *p)
{
    int d = 0; bool str = false;
    for (; *p; p++) {
        if (str) { if (*p == '\\' && p[1]) p++; else if (*p == '"') str = false; }
        else if (*p == '"') str = true;
        else if (*p == '{' || *p == '[') { if (++d > 8) return false; }
        else if (*p == '}' || *p == ']') d--;
    }
    return true;
}

static void store_latest(const char *s, size_t len)
{
    portENTER_CRITICAL(&s_mux);
    if (len >= LATEST_MAIN_MAX) len = LATEST_MAIN_MAX - 1;
    memcpy(s_latest, s, len);
    s_latest[len] = 0;
    s_latest_len = len;
    s_count++;
    s_last_us = esp_timer_get_time();
    s_has_data = true;
    portEXIT_CRITICAL(&s_mux);
}

static void store_nfull(const char *s, size_t len)
{
    portENTER_CRITICAL(&s_mux);
    size_t max = sizeof s_latest - LATEST_MAIN_MAX;
    if (len >= max) len = max - 1;
    memcpy(s_latest + LATEST_MAIN_MAX, s, len);
    s_latest[LATEST_MAIN_MAX + len] = 0;
    s_nf_len = len;
    s_nf_ver++;
    portEXIT_CRITICAL(&s_mux);
}

static void ble_srv_feed(const uint8_t *data, size_t len)
{
    for (size_t i = 0; i < len; i++) {
        char c = (char)data[i];
        if (c == '\n' || c == '\r') {
            if (s_rx_len > 0) {
                s_rx_buf[s_rx_len] = 0;
                if (!strstr(s_rx_buf, "\"tok\":\"" BLE_TOKEN "\"")) {
                    ESP_LOGW(TAG, "BLE: linie fara token (%u B) ignorata", (unsigned)s_rx_len);
                    s_rx_len = 0;
                } else {
                const char *nf = strstr(s_rx_buf, "\"nfull\":");
                if (nf) {
                    const char *p = nf + 8;
                    size_t plen = (size_t)((s_rx_buf + s_rx_len - 1) - p);
                    if (s_rx_buf[s_rx_len - 1] == '}' && plen > 0 && plen < 6000)
                        store_nfull(p, plen);
                    ESP_LOGI(TAG, "NF primit: %u B", (unsigned)plen);
                    s_rx_len = 0;
                } else {
                const char *wp = strstr(s_rx_buf, "\"wifi\":");
                if (wp) {
                    wp += 7;
                    while (*wp == ' ') wp++;
                    if (*wp == '1' || *wp == '0') smeg_wifi_request(*wp == '1');
                }
                const char *up = strstr(s_rx_buf, "\"usbmode\":");
                if (up) {
                    up += 10;
                    while (*up == ' ') up++;
                    if (*up == '1' || *up == '0') {
                        int want = (*up == '1');
                        if (eem_usb_test_mode() != want) {
                            eem_set_usb_test_mode(want);
                            ESP_LOGW(TAG, "USB mod schimbat -> %s, reboot", want ? "TEST" : "PSA");
                            wifi_cfg_reboot_later();
                        }
                    }
                }
                const char *dp = strstr(s_rx_buf, "\"disp\":");
                if (dp) {
                    dp += 7;
                    while (*dp == ' ') dp++;
                    if (*dp == '1' || *dp == '0') {
                        bool want_off = (*dp == '0');
                        if (smeg_display_is_off() != want_off) {
                            smeg_display_set_off(want_off);
                            ESP_LOGI(TAG, "Display %s", want_off ? "OPRIT" : "PORNIT");
                        }
                    }
                }
                const char *ss = strstr(s_rx_buf, "\"src\":");
                if (ss) {
                    int v = atoi(ss + 6);
                    if (v != s_last_src_seq) {
                        s_last_src_seq = v;
                        ESP_LOGI(TAG, "comanda src=%d", v);
                        eem_source_bt_request(0);
                    }
                }
                const char *ass = strstr(s_rx_buf, "\"asrc\":");
                if (ass) {
                    int v = atoi(ass + 7);
                    if (v != s_last_asrc_seq) {
                        s_last_asrc_seq = v;
                        ESP_LOGI(TAG, "comanda asrc=%d", v);
                        eem_source_bt_request(1);
                    }
                }
                const char *scs = strstr(s_rx_buf, "\"scr\":");
                if (scs) {
                    int v = atoi(scs + 6);
                    if (v != s_last_scr_seq) {
                        s_last_scr_seq = v;
                        ESP_LOGI(TAG, "comanda scr=%d", v);
                        eem_screen_test_request();
                    }
                }
                const char *as = strstr(s_rx_buf, "\"autoscr\":");
                if (as) {
                    as += 10;
                    while (*as == ' ') as++;
                    if (*as == '1' || *as == '0') {
                        int want = (*as == '1');
                        if (eem_auto_screen() != want) {
                            eem_set_auto_screen(want);
                            ESP_LOGI(TAG, "Auto ecran Internet %s", want ? "PORNIT" : "OPRIT");
                        }
                    }
                }
                const char *ip = strstr(s_rx_buf, "\"usbiad\":");
                if (ip) {
                    ip += 9;
                    while (*ip == ' ') ip++;
                    if (*ip == '1' || *ip == '0') {
                        int want = (*ip == '1');
                        if (eem_usb_iad_mode() != want) {
                            eem_set_usb_iad(want);
                            ESP_LOGW(TAG, "USB IAD schimbat -> %s, reboot", want ? "ON (0xEF+IAD)" : "OFF");
                            wifi_cfg_reboot_later();
                        }
                    }
                }
                if (depth_ok(s_rx_buf)) store_latest(s_rx_buf, s_rx_len);
                ESP_LOGD(TAG, "RX %u bytes", (unsigned)s_rx_len);
                s_rx_len = 0;
                }
                }
            }
        } else if (s_rx_len < sizeof(s_rx_buf) - 1) {
            s_rx_buf[s_rx_len++] = c;
        } else {
            s_rx_len = 0;    // prea lung, reseteaza
        }
    }
}

static int chr_access(uint16_t conn_handle, uint16_t attr_handle,
                      struct ble_gatt_access_ctxt *ctxt, void *arg)
{
    if (ctxt->op == BLE_GATT_ACCESS_OP_WRITE_CHR) {
        // doar centralul imperecheat (legatura criptata) poate scrie
        struct ble_gap_conn_desc sec;
        if (ble_gap_conn_find(conn_handle, &sec) != 0 || !sec.sec_state.encrypted)
            return BLE_ATT_ERR_INSUFFICIENT_AUTHEN;
        uint16_t len = OS_MBUF_PKTLEN(ctxt->om);
        uint8_t chunk[512];
        if (len > sizeof chunk) len = sizeof chunk;
        uint16_t out = 0;
        if (ble_hs_mbuf_to_flat(ctxt->om, chunk, len, &out) == 0 && out > 0) {
            ble_srv_feed(chunk, out);
        }
        return 0;
    }
    if (ctxt->op == BLE_GATT_ACCESS_OP_READ_CHR && attr_handle == s_tx_val_handle) {
        const char *msg = DEVICE_NAME "\n";
        int rc = os_mbuf_append(ctxt->om, msg, strlen(msg));
        return rc == 0 ? 0 : BLE_ATT_ERR_INSUFFICIENT_RES;
    }
    return BLE_ATT_ERR_UNLIKELY;
}

static const struct ble_gatt_svc_def s_gatt_svcs[] = {
    {
        .type = BLE_GATT_SVC_TYPE_PRIMARY,
        .uuid = &s_svc_uuid.u,
        .characteristics = (struct ble_gatt_chr_def[]) {
            {
                .uuid = &s_rx_uuid.u,
                .access_cb = chr_access,
                // scrierea datelor cere legatura criptata (Just Works) + tokenul trimis de APK
                .flags = BLE_GATT_CHR_F_WRITE | BLE_GATT_CHR_F_WRITE_NO_RSP | BLE_GATT_CHR_F_WRITE_ENC,
            },
            {
                .uuid = &s_tx_uuid.u,
                .access_cb = chr_access,
                .val_handle = &s_tx_val_handle,
                .flags = BLE_GATT_CHR_F_NOTIFY | BLE_GATT_CHR_F_READ | BLE_GATT_CHR_F_READ_ENC,
            },
            { 0 },
        },
    },
    { 0 },
};

static int gap_event(struct ble_gap_event *event, void *arg);

static void start_advertising(void)
{
    struct ble_hs_adv_fields fields = {0};
    fields.flags = BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP;
    fields.name = (uint8_t *)DEVICE_NAME;
    fields.name_len = strlen(DEVICE_NAME);
    fields.name_is_complete = 1;
    int rc = ble_gap_adv_set_fields(&fields);
    if (rc) {
        ESP_LOGE(TAG, "adv fields %d", rc);
        return;
    }
    struct ble_hs_adv_fields rsp = {0};
    rsp.uuids128 = &s_svc_uuid;
    rsp.num_uuids128 = 1;
    rsp.uuids128_is_complete = 1;
    rc = ble_gap_adv_rsp_set_fields(&rsp);
    if (rc) ESP_LOGW(TAG, "adv rsp %d", rc);

    struct ble_gap_adv_params params = {0};
    params.conn_mode = BLE_GAP_CONN_MODE_UND;
    params.disc_mode = BLE_GAP_DISC_MODE_GEN;
    params.itvl_min = BLE_GAP_ADV_ITVL_MS(100);
    params.itvl_max = BLE_GAP_ADV_ITVL_MS(150);
    rc = ble_gap_adv_start(s_own_addr_type, NULL, BLE_HS_FOREVER, &params, gap_event, NULL);
    if (rc) ESP_LOGE(TAG, "adv start %d", rc);
    else ESP_LOGI(TAG, "advertising " DEVICE_NAME);
}

static int gap_event(struct ble_gap_event *event, void *arg)
{
    switch (event->type) {
    case BLE_GAP_EVENT_CONNECT:
        if (event->connect.status == 0) {
            s_conn_handle = event->connect.conn_handle;
            s_notify_enabled = false;
            ESP_LOGI(TAG, "connected handle=%d", s_conn_handle);
        } else {
            ESP_LOGW(TAG, "connect failed %d", event->connect.status);
            start_advertising();
        }
        return 0;
    case BLE_GAP_EVENT_DISCONNECT:
        ESP_LOGI(TAG, "disconnected reason=%d", event->disconnect.reason);
        s_conn_handle = BLE_HS_CONN_HANDLE_NONE;
        s_notify_enabled = false;
        start_advertising();
        return 0;
    case BLE_GAP_EVENT_ADV_COMPLETE:
        start_advertising();
        return 0;
    case BLE_GAP_EVENT_SUBSCRIBE:
        if (event->subscribe.attr_handle == s_tx_val_handle) {
            s_notify_enabled = event->subscribe.cur_notify;
            ESP_LOGI(TAG, "notify %s", s_notify_enabled ? "on" : "off");
        }
        return 0;
    case BLE_GAP_EVENT_MTU:
        ESP_LOGI(TAG, "mtu %d", event->mtu.value);
        return 0;
    case BLE_GAP_EVENT_ENC_CHANGE:
        ESP_LOGI(TAG, "enc change status=%d", event->enc_change.status);
        return 0;
    case BLE_GAP_EVENT_REPEAT_PAIRING: {
        // telefonul si-a uitat perechea (sau reinstall): stergem cheia veche si reimperechem
        struct ble_gap_conn_desc desc;
        if (ble_gap_conn_find(event->repeat_pairing.conn_handle, &desc) == 0) {
            ble_store_util_delete_peer(&desc.peer_id_addr);
            ESP_LOGI(TAG, "repeat pairing: cheie veche stearsa");
        }
        return BLE_GAP_REPEAT_PAIRING_RETRY;
    }
    default:
        return 0;
    }
}

static void on_sync(void)
{
    int rc = ble_hs_util_ensure_addr(0);
    if (rc) {
        ESP_LOGE(TAG, "ensure_addr %d", rc);
        return;
    }
    rc = ble_hs_id_infer_auto(0, &s_own_addr_type);
    if (rc) {
        ESP_LOGE(TAG, "infer addr %d", rc);
        return;
    }
    uint8_t addr[6] = {0};
    ble_hs_id_copy_addr(s_own_addr_type, addr, NULL);
    ESP_LOGI(TAG, "addr %02X:%02X:%02X:%02X:%02X:%02X",
             addr[5], addr[4], addr[3], addr[2], addr[1], addr[0]);
    start_advertising();
}

static void on_reset(int reason)
{
    ESP_LOGW(TAG, "reset %d", reason);
}

static void host_task(void *param)
{
    nimble_port_run();
    nimble_port_freertos_deinit();
}

void ble_srv_init(void)
{
    esp_log_level_set("NimBLE", ESP_LOG_WARN);
    esp_err_t e = nimble_port_init();
    if (e != ESP_OK) {
        ESP_LOGE(TAG, "nimble init %d", e);
        return;
    }
    ble_hs_cfg.reset_cb = on_reset;
    ble_hs_cfg.sync_cb = on_sync;
    // securitate: LE Secure Connections Just Works + bonding (1 pereche), chei in NVS;
    // autentificarea aplicatiei se face cu tokenul din APK trimis in fiecare linie BLE
    ble_hs_cfg.sm_io_cap = BLE_SM_IO_CAP_NO_IO;
    ble_hs_cfg.sm_bonding = 1;
    ble_hs_cfg.sm_mitm = 0;
    ble_hs_cfg.sm_sc = 1;
    ble_hs_cfg.sm_our_key_dist = BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID;
    ble_hs_cfg.sm_their_key_dist = BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID;
    ble_hs_cfg.store_status_cb = ble_store_util_status_rr;
    ble_svc_gap_init();
    ble_svc_gatt_init();
    ble_svc_gap_device_name_set(DEVICE_NAME);
    int rc = ble_gatts_count_cfg(s_gatt_svcs);
    if (rc) {
        ESP_LOGE(TAG, "count_cfg %d", rc);
        return;
    }
    rc = ble_gatts_add_svcs(s_gatt_svcs);
    if (rc) {
        ESP_LOGE(TAG, "add_svcs %d", rc);
        return;
    }
    ble_store_config_init();
    nimble_port_freertos_init(host_task);
    ESP_LOGI(TAG, "BLE init OK (securizat, 1 pereche)");
}

// sterge perechea BLE (buton in portalul ESP): telefonul se reimperechiaza automat
void ble_srv_reset_bonds(void)
{
    ble_store_clear();
    uint16_t ch = s_conn_handle;
    if (ch != BLE_HS_CONN_HANDLE_NONE) {
        ble_gap_terminate(ch, BLE_ERR_REM_USER_CONN_TERM);
    }
    ESP_LOGI(TAG, "pereche BLE stearsa");
}

bool ble_srv_connected(void)
{
    return s_conn_handle != BLE_HS_CONN_HANDLE_NONE;
}

uint32_t ble_srv_count(void)
{
    return s_count;
}

uint32_t ble_srv_age_ms(void)
{
    if (!s_has_data) return 0xFFFFFFFFu;
    int64_t d = (esp_timer_get_time() - s_last_us) / 1000;
    if (d < 0) d = 0;
    return (uint32_t)d;
}

// pentru /api/phone (oricine de pe WiFi): aceleasi date, fara textele notificarilor
size_t ble_srv_get_public(char *out, size_t outsz)
{
    if (!out || outsz == 0) return 0;
    out[0] = 0;
    size_t n = ble_srv_get_data(out, outsz);
    if (n == 0) return 0;
    cJSON *r = cJSON_Parse(out);
    out[0] = 0;
    if (!r) return 0;                       // ce nu se poate filtra nu se trimite
    cJSON *o = cJSON_CreateObject();        // lista de campuri PERMISE; restul (lista, nw, cmds) nu iese
    cJSON *on = cJSON_AddObjectToObject(o, "notif");
    static const char *top[] = { "battery", "charging", "signal", "ts" };
    static const char *sub[] = { "enabled", "v", "count", "ls" };
    cJSON *n2 = cJSON_GetObjectItem(r, "notif");
    for (int i = 0; i < 4; i++) {
        cJSON *v = cJSON_GetObjectItem(r, top[i]);
        if (cJSON_IsNumber(v) || cJSON_IsBool(v)) cJSON_AddItemToObject(o, top[i], cJSON_Duplicate(v, false));
        v = cJSON_GetObjectItem(n2, sub[i]);
        if (cJSON_IsNumber(v) || cJSON_IsBool(v)) cJSON_AddItemToObject(on, sub[i], cJSON_Duplicate(v, false));
    }
    if (!cJSON_PrintPreallocated(o, out, (int)outsz, false)) out[0] = 0;
    cJSON_Delete(o);
    cJSON_Delete(r);
    return strlen(out);
}

size_t ble_srv_get_nfull(char *out, size_t outsz, uint32_t *ver)
{
    if (!out || outsz < 2) return 0;
    portENTER_CRITICAL(&s_mux);
    size_t n = 0;
    if (s_nf_len > 0) {
        n = s_nf_len < outsz - 1 ? s_nf_len : outsz - 1;
        memcpy(out, s_latest + LATEST_MAIN_MAX, n);
        out[n] = 0;
    }
    if (ver) *ver = s_nf_ver;
    portEXIT_CRITICAL(&s_mux);
    return n;
}

size_t ble_srv_get_data(char *out, size_t outsz)
{
    if (!out || outsz < 2) return 0;
    portENTER_CRITICAL(&s_mux);
    size_t n = 0;
    if (s_has_data && s_latest_len > 0) {
        n = s_latest_len < outsz - 1 ? s_latest_len : outsz - 1;
        memcpy(out, s_latest, n);
        out[n] = 0;
    }
    portEXIT_CRITICAL(&s_mux);
    return n;
}

void ble_srv_ensure_adv(void)
{
    if (s_conn_handle != BLE_HS_CONN_HANDLE_NONE) return;
    if (ble_gap_adv_active()) return;
    ESP_LOGW(TAG, "adv inactiv -> repornesc");
    start_advertising();
}

void ble_srv_notify(const char *msg)
{
    if (!msg || !*msg || s_conn_handle == BLE_HS_CONN_HANDLE_NONE || !s_notify_enabled || !s_tx_val_handle) return;
    size_t len = strlen(msg);
    uint16_t mtu = ble_att_mtu(s_conn_handle);
    size_t chunk = (mtu > 3) ? (size_t)(mtu - 3) : 20;
    if (chunk > 180) chunk = 180;
    if (chunk < 2) chunk = 2;
    char out[192];
    size_t pos = 0;
    while (pos < len) {
        size_t n = len - pos;
        if (n > chunk - 1) n = chunk - 1;
        memcpy(out, msg + pos, n);
        out[n++] = '\n';
        struct os_mbuf *om = ble_hs_mbuf_from_flat(out, n);
        if (!om) break;
        if (ble_gatts_notify_custom(s_conn_handle, s_tx_val_handle, om) != 0) break;
        pos += n - 1;
    }
}

