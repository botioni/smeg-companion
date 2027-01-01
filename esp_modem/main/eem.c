// CDC-EEM device (TinyUSB class driver custom) + netif lwIP + server HTTP pentru unitatea SMEG+.
// Referinta: psakey (gadget Linux eem 243a:0001, cheie 192.168.0.2/30, web pe :8080).
#include <string.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdarg.h>
#include <errno.h>
#include <fcntl.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_err.h"
#include "esp_system.h"
#include "esp_netif.h"
#include "esp_netif_net_stack.h"
#include "esp_http_server.h"
#include "cJSON.h"
#include <ctype.h>
#include "lwip/sockets.h"
#include "esp_timer.h"
#include "nvs.h"
#include "driver/sdmmc_host.h"
#include "driver/sdmmc_types.h"
#include "sdmmc_cmd.h"
#include "esp_vfs_fat.h"
#include "freertos/semphr.h"
#include "tinyusb.h"
#include "tinyusb_default_config.h"
#include "tusb.h"
#include "device/usbd_pvt.h"
#include "eem.h"
#include "ble_srv.h"
#include "fw_ver.h"
#include "page_build.h"

static const char *TAG = "eem";

#define EEM_BUF      1600           // multiplu de 64
#define TX_SLOTS     8
#define FRAME_MAX    1514
#define BLE_MAIN_MAX 2816           // JSON principal BLE (LATEST_MAIN_MAX 2800 + NUL)

// ---------------- descriptori ----------------
static int s_usb_test = 0;
static int s_usb_iad = 0;   // 1 = composite MISC/IAD (bDeviceClass 0xEF/0x02/0x01 + IAD); implicit OFF
static volatile int s_auto_screen = 1;
static volatile int64_t s_last_http_us = 0;
static volatile int s_scr_state = 0;
static volatile uint32_t s_scr_tries = 0;
static volatile uint32_t s_scr_kim = 0;
static volatile int s_scr_force = 0;
static volatile int s_src_force = 0;
static volatile int s_src_auto = 0;

static void diagf(const char *fmt, ...)
{
    char b[160];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(b, sizeof b, fmt, ap);
    va_end(ap);
    ble_srv_notify(b);
}

static void diag_raw(const char *tag, const char *s)
{
    char b[72];
    size_t o = 0;
    if (s) {
        for (size_t i = 0; s[i] && o + 1 < sizeof b; i++) {
            unsigned char c = (unsigned char)s[i];
            if (c == '\r' || c == '\n') c = ' ';
            b[o++] = (c >= 32 && c < 127) ? (char)c : '.';
        }
    }
    b[o] = 0;
    diagf("%s raw='%s'", tag, b);
}

int eem_usb_test_mode(void) { return s_usb_test; }

void eem_set_usb_test_mode(int test)
{
    s_usb_test = test ? 1 : 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_u8(h, "usb_mode", (uint8_t)s_usb_test);
        nvs_commit(h);
        nvs_close(h);
    }
}

static void usb_test_load(void)
{
    // cheie noua: implicit 0 = PSA key normal (243a:0001), care merge in masina (inclusiv MSC)
    // 1 = SMEG Composite generic VID (1d6b:0104), doar la cerere din Bridge
    uint8_t v = 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        if (nvs_get_u8(h, "usb_mode", &v) != ESP_OK) v = 0;
        nvs_close(h);
    }
    s_usb_test = v ? 1 : 0;
}

static void auto_screen_load(void)
{
    uint8_t v = 1;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        if (nvs_get_u8(h, "autoscr", &v) != ESP_OK) v = 1;
        nvs_close(h);
    }
    s_auto_screen = v ? 1 : 0;
}

int eem_auto_screen(void) { return s_auto_screen; }
int eem_screen_state(void) { return s_scr_state; }
unsigned eem_screen_tries(void) { return (unsigned)s_scr_tries; }
unsigned eem_screen_kim(void) { return (unsigned)s_scr_kim; }
void eem_screen_test_request(void) { s_scr_force = 1; }
void eem_source_bt_request(int check_last) {
    if (check_last) s_src_auto = 1; else s_src_force = 1;
}

void eem_set_auto_screen(int on)
{
    s_auto_screen = on ? 1 : 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_u8(h, "autoscr", (uint8_t)(on ? 1 : 0));
        nvs_commit(h);
        nvs_close(h);
    }
}

int eem_usb_iad_mode(void) { return s_usb_iad; }

void eem_set_usb_iad(int on)
{
    s_usb_iad = on ? 1 : 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_u8(h, "usb_iad2", (uint8_t)s_usb_iad);
        nvs_commit(h);
        nvs_close(h);
    }
}

static void usb_iad_load(void)
{
    // cheie noua: vechea valoare (posibil lasata ON din teste Windows) e ignorata => OFF dupa update
    uint8_t v = 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        if (nvs_get_u8(h, "usb_iad2", &v) != ESP_OK) v = 0;
        nvs_close(h);
    }
    s_usb_iad = v ? 1 : 0;
}

static const tusb_desc_device_t s_dev_desc = {
    .bLength = sizeof(tusb_desc_device_t),
    .bDescriptorType = TUSB_DESC_DEVICE,
    .bcdUSB = 0x0200,
    .bDeviceClass = 0x00,
    .bDeviceSubClass = 0x00,
    .bDeviceProtocol = 0x00,
    .bMaxPacketSize0 = CFG_TUD_ENDPOINT0_SIZE,
    .idVendor = 0x243a,             // Peugeot
    .idProduct = 0x0001,            // Connect Apps
    .bcdDevice = 0x0226,
    .iManufacturer = 0x01,
    .iProduct = 0x02,
    .iSerialNumber = 0x03,
    .bNumConfigurations = 0x01,
};

// Mod experimental: acelasi composite EEM+MSC, dar VID/PID generic (fara quirk-ul 243a)
static const tusb_desc_device_t s_dev_desc_test = {
    .bLength = sizeof(tusb_desc_device_t),
    .bDescriptorType = TUSB_DESC_DEVICE,
    .bcdUSB = 0x0200,
    .bDeviceClass = 0x00,
    .bDeviceSubClass = 0x00,
    .bDeviceProtocol = 0x00,
    .bMaxPacketSize0 = CFG_TUD_ENDPOINT0_SIZE,
    .idVendor = 0x1d6b,             // Linux Foundation
    .idProduct = 0x0104,            // Multifunction Composite Gadget
    .bcdDevice = 0x0100,
    .iManufacturer = 0x01,
    .iProduct = 0x02,
    .iSerialNumber = 0x03,
    .bNumConfigurations = 0x01,
};

static const char s_lang[2] = { 0x09, 0x04 };
static const char *s_strings[] = { s_lang, "Aperture Science", "PSAKey", "CAFEDECA" };
static const char *s_strings_test[] = { s_lang, "SMEG", "SMEG Composite", "SMEG0001" };

#define EP_EEM_OUT 0x01
#define EP_EEM_IN  0x81
#define EP_MSC_OUT 0x02
#define EP_MSC_IN  0x82
#define CFG_LEN (9 + (9 + 7 + 7) + (9 + 7 + 7))
static const uint8_t s_cfg_desc[CFG_LEN] = {
    TUD_CONFIG_DESCRIPTOR(1, 2, 0, CFG_LEN, 0x80, 500),
    // interfata 0: stick fara mediu, ca la cheia psakey (clasa 8, SCSI, bulk-only)
    9, TUSB_DESC_INTERFACE, 0, 0, 2, 0x08, 0x06, 0x50, 0,
    7, TUSB_DESC_ENDPOINT, EP_MSC_IN,  TUSB_XFER_BULK, 64, 0, 0,
    7, TUSB_DESC_ENDPOINT, EP_MSC_OUT, TUSB_XFER_BULK, 64, 0, 0,
    // interfata EEM: clasa 2 (CDC), subclasa 0x0C (EEM), protocol 0x07 (EEM)
    9, TUSB_DESC_INTERFACE, 1, 0, 2, 0x02, 0x0C, 0x07, 0,
    7, TUSB_DESC_ENDPOINT, EP_EEM_IN,  TUSB_XFER_BULK, 64, 0, 0,
    7, TUSB_DESC_ENDPOINT, EP_EEM_OUT, TUSB_XFER_BULK, 64, 0, 0,
};

// Varianta composite "MISC/IAD" (ca exemplul TinyUSB cdc_msc): device class 0xEF/0x02/0x01
// + un IAD inainte de fiecare interfata. Se foloseste doar cand s_usb_iad=1 (implicit OFF).
static const tusb_desc_device_t s_dev_desc_iad = {
    .bLength = sizeof(tusb_desc_device_t),
    .bDescriptorType = TUSB_DESC_DEVICE,
    .bcdUSB = 0x0200,
    .bDeviceClass = 0xEF,
    .bDeviceSubClass = 0x02,
    .bDeviceProtocol = 0x01,
    .bMaxPacketSize0 = CFG_TUD_ENDPOINT0_SIZE,
    .idVendor = 0x243a,
    .idProduct = 0x0001,
    .bcdDevice = 0x0226,
    .iManufacturer = 0x01,
    .iProduct = 0x02,
    .iSerialNumber = 0x03,
    .bNumConfigurations = 0x01,
};

static const tusb_desc_device_t s_dev_desc_test_iad = {
    .bLength = sizeof(tusb_desc_device_t),
    .bDescriptorType = TUSB_DESC_DEVICE,
    .bcdUSB = 0x0200,
    .bDeviceClass = 0xEF,
    .bDeviceSubClass = 0x02,
    .bDeviceProtocol = 0x01,
    .bMaxPacketSize0 = CFG_TUD_ENDPOINT0_SIZE,
    .idVendor = 0x1d6b,
    .idProduct = 0x0104,
    .bcdDevice = 0x0100,
    .iManufacturer = 0x01,
    .iProduct = 0x02,
    .iSerialNumber = 0x03,
    .bNumConfigurations = 0x01,
};

#define CFG_LEN_IAD (9 + (8 + 9 + 7 + 7) + (8 + 9 + 7 + 7))
static const uint8_t s_cfg_desc_iad[CFG_LEN_IAD] = {
    TUD_CONFIG_DESCRIPTOR(1, 2, 0, CFG_LEN_IAD, 0x80, 500),
    // IAD + interfata 0: Mass Storage (o singura interfata)
    8, TUSB_DESC_INTERFACE_ASSOCIATION, 0, 1, 0x08, 0x06, 0x50, 0,
    9, TUSB_DESC_INTERFACE, 0, 0, 2, 0x08, 0x06, 0x50, 0,
    7, TUSB_DESC_ENDPOINT, EP_MSC_IN,  TUSB_XFER_BULK, 64, 0, 0,
    7, TUSB_DESC_ENDPOINT, EP_MSC_OUT, TUSB_XFER_BULK, 64, 0, 0,
    // IAD + interfata 1: CDC-EEM (o singura interfata)
    8, TUSB_DESC_INTERFACE_ASSOCIATION, 1, 1, 0x02, 0x0C, 0x07, 0,
    9, TUSB_DESC_INTERFACE, 1, 0, 2, 0x02, 0x0C, 0x07, 0,
    7, TUSB_DESC_ENDPOINT, EP_EEM_IN,  TUSB_XFER_BULK, 64, 0, 0,
    7, TUSB_DESC_ENDPOINT, EP_EEM_OUT, TUSB_XFER_BULK, 64, 0, 0,
};

// ---------------- stare ----------------
static uint8_t s_ep_in, s_ep_out;
static uint8_t s_msc_in, s_msc_out;
static uint8_t s_msc_itf, s_eem_itf;
static volatile uint8_t s_msc_opened;
static volatile uint32_t s_msc_cmds;
static volatile uint32_t s_msc_raw;
static volatile uint8_t s_msc_out_armed;
static volatile int s_sd_err;
static uint8_t s_msc_state;             // 0 asteapta CBW, 1 date, 2 CSW
static volatile bool s_mounted;
static volatile bool s_tx_busy;
static volatile bool s_zlp_pending;
static volatile uint8_t s_inflight;      // 0 nimic, 1 slot, 2 ZLP
static uint8_t s_rx_buf[EEM_BUF] TU_ATTR_ALIGNED(4);

typedef struct { uint8_t d[EEM_BUF]; uint16_t len; } TU_ATTR_ALIGNED(4) slot_t;   // d trebuie multiplu de 4 (DMA)
_Static_assert(sizeof(slot_t) % 4 == 0 && offsetof(slot_t, d) == 0, "slot nealiniat");
static slot_t s_slot[TX_SLOTS] TU_ATTR_ALIGNED(4);
static volatile uint8_t s_head, s_tail;     // head = scriere, tail = in curs de trimitere
static portMUX_TYPE s_mux = portMUX_INITIALIZER_UNLOCKED;

static volatile uint32_t s_rx_frames, s_tx_frames, s_tx_calls, s_echo, s_http, s_drop;
static esp_netif_t *s_netif;

// ---------------- TX ----------------
static void tx_pump(void *arg)
{
    (void)arg;
    if (!s_ep_in || s_tx_busy) return;
    if (s_zlp_pending) {
        s_zlp_pending = false;
        s_tx_busy = true;
        s_inflight = 2;
        if (!usbd_edpt_xfer(0, s_ep_in, s_slot[0].d, 0, false)) { s_tx_busy = false; s_inflight = 0; }
        return;
    }
    if (s_tail == s_head) return;
    slot_t *s = &s_slot[s_tail % TX_SLOTS];
    s_tx_busy = true;
    s_inflight = 1;
    if (!usbd_edpt_xfer(0, s_ep_in, s->d, s->len, false)) {
        s_tx_busy = false;
        s_inflight = 0;
        s_tail++;               // renunta la pachet
    }
}

static bool slot_push_eem(const uint8_t *frame, uint16_t len)
{
    bool ok = false;
    uint16_t pl = (uint16_t)(len + 4);
    uint16_t total = (uint16_t)(len + 6);
    uint16_t padded = ((total % 64) == 0) ? (uint16_t)(total + 2) : total;
    if (padded > EEM_BUF) return false;
    portENTER_CRITICAL(&s_mux);
    if ((uint8_t)(s_head - s_tail) < TX_SLOTS) {
        slot_t *s = &s_slot[s_head % TX_SLOTS];
        s->d[0] = pl & 0xFF;
        s->d[1] = (pl >> 8) & 0x3F;      // bmType=0 (data), bmCRC=0 (deadbeef)
        memcpy(s->d + 2, frame, len);
        s->d[2 + len + 0] = 0xDE; s->d[2 + len + 1] = 0xAD;   // CRC santinela big-endian (ca f_eem)
        s->d[2 + len + 2] = 0xBE; s->d[2 + len + 3] = 0xEF;
        if (padded > total) { s->d[total] = 0; s->d[total + 1] = 0; }
        s->len = padded;
        s_head++;
        ok = true;
    }
    portEXIT_CRITICAL(&s_mux);
    if (!ok) s_drop++;
    return ok;
}

static bool slot_push(const uint8_t *hdr_and_payload, uint16_t len)
{
    bool ok = false;
    portENTER_CRITICAL(&s_mux);
    if ((uint8_t)(s_head - s_tail) < TX_SLOTS) {
        slot_t *s = &s_slot[s_head % TX_SLOTS];
        memcpy(s->d, hdr_and_payload, len);
        if ((len % 64) == 0) { s->d[len] = 0; s->d[len + 1] = 0; len += 2; }
        s->len = len;
        s_head++;
        ok = true;
    }
    portEXIT_CRITICAL(&s_mux);
    if (!ok) s_drop++;
    return ok;
}

// lwIP -> USB: frame Ethernet -> pachet EEM data (header 2 + frame + CRC 0xdeadbeef)
static esp_err_t eem_transmit(void *h, void *buffer, size_t len)
{
    (void)h;
    s_tx_calls++;
    if (!s_mounted || len == 0 || len > FRAME_MAX) {
        ESP_LOGW(TAG, "tx drop: mounted=%d len=%u", (int)s_mounted, (unsigned)len);
        return ESP_OK;
    }
    if (slot_push_eem((const uint8_t *)buffer, (uint16_t)len)) {
        s_tx_frames++;
        usbd_defer_func(tx_pump, NULL, false);
    }
    return ESP_OK;
}

static esp_err_t eem_transmit_wrap(void *h, void *buffer, size_t len) { return eem_transmit(h, buffer, len); }

static void eem_free_rx(void *h, void *buffer) { (void)h; free(buffer); }

// ---------------- RX ----------------
static void rx_frame(const uint8_t *f, size_t n)
{
    s_rx_frames++;
    if (!s_netif || n < 14) return;
    void *copy = malloc(n);
    if (!copy) return;
    memcpy(copy, f, n);
    esp_netif_receive(s_netif, copy, n, NULL);   // netif elibereaza copy si la eroare (eem_free_rx)
}

static void rx_parse(const uint8_t *b, size_t n)
{
    size_t i = 0;
    while (i + 2 <= n) {
        uint16_t h = (uint16_t)(b[i] | (b[i + 1] << 8));
        i += 2;
        if (h == 0) continue;
        if (h & 0x8000) {                               // comanda EEM
            unsigned cmd = (h >> 11) & 7, param = h & 0x7FF;
            if (cmd == 0) {                             // Echo -> EchoResponse cu acelasi payload
                s_echo++;
                if (i + param > n) break;
                if (param > 1024) { i += param; continue; }   // nu incape in tmp
                uint8_t tmp[2 + 1024];
                uint16_t rh = 0x8000 | (1 << 11) | param;
                tmp[0] = rh & 0xFF; tmp[1] = rh >> 8;
                memcpy(tmp + 2, b + i, param);
                if (slot_push(tmp, (uint16_t)(2 + param))) usbd_defer_func(tx_pump, NULL, false);
                i += param;
            } else if (cmd == 1) {                      // EchoResponse
                if (i + param > n) break;
                i += param;
            }                                           // Suspend/Response hints, Tickle: fara payload
        } else {                                        // frame Ethernet + CRC32
            size_t len = h & 0x3FFF;
            if (len < 4 || i + len > n) break;
            rx_frame(b + i, len - 4);
            i += len;
        }
    }
}

// ---------------- driver de clasa TinyUSB ----------------
static void d_init(void) {}
static bool d_deinit(void) { return true; }
static void d_reset(uint8_t rhport)
{
    (void)rhport;
    s_ep_in = s_ep_out = 0;
    s_msc_in = s_msc_out = 0;
    s_msc_itf = 0; s_eem_itf = 1;
    s_msc_state = 0;
    s_msc_out_armed = 0;
    s_tx_busy = false;
    s_zlp_pending = false;
    s_inflight = 0;
    s_head = s_tail = 0;
    s_mounted = false;
}

// ---------------- MSC: card SD real (SDMMC) ----------------
static uint8_t s_cbw[64] TU_ATTR_ALIGNED(4);
static uint8_t s_msc_data[512] TU_ATTR_ALIGNED(4);
static uint8_t s_csw[13] TU_ATTR_ALIGNED(4);
// transferuri cu cardul in blocuri de mai multe sectoare (CMD18/CMD25); un singur sector = ~160 KB/s la scriere
#define MSC_BUF 4096
static uint8_t s_msc_buf[MSC_BUF] TU_ATTR_ALIGNED(4);
static uint8_t s_sense_key, s_asc;
static uint8_t s_msc_state;              // 0 CBW, 1 data IN, 2 data OUT, 3 CSW
static uint8_t s_msc_status, s_msc_residue_set;
static uint32_t s_msc_tag;
static uint32_t s_msc_want, s_msc_total, s_msc_done, s_msc_residue;
static uint32_t s_msc_lba, s_msc_blocks;
static bool s_msc_is_read, s_msc_small;
static bool s_sd_tried;
static int64_t s_sd_try_us;
static sdmmc_card_t *s_sd_card;
static bool s_sd_ok;
static SemaphoreHandle_t s_sd_mtx;
#define SD_MOUNT "/sdcard"

static uint32_t be32(const uint8_t *b) { return ((uint32_t)b[0] << 24) | ((uint32_t)b[1] << 16) | ((uint32_t)b[2] << 8) | b[3]; }

void eem_sd_init(void)
{
    if (!s_sd_mtx) s_sd_mtx = xSemaphoreCreateMutex();
}
void eem_sd_lock(void)
{
    if (!s_sd_mtx) eem_sd_init();
    if (s_sd_mtx) xSemaphoreTake(s_sd_mtx, portMAX_DELAY);
}
void eem_sd_unlock(void)
{
    if (s_sd_mtx) xSemaphoreGive(s_sd_mtx);
}

static bool sd_ensure_locked(void)
{
    if (s_sd_ok && s_sd_card) return true;
    int64_t now = esp_timer_get_time();
    if (s_sd_tried && now - s_sd_try_us < 2000000) return false;
    s_sd_tried = true;
    s_sd_try_us = now;
    sdmmc_host_t host = SDMMC_HOST_DEFAULT();
    host.slot = SDMMC_HOST_SLOT_1;
    host.max_freq_khz = 20000;
    sdmmc_slot_config_t slot = SDMMC_SLOT_CONFIG_DEFAULT();
    slot.clk = GPIO_NUM_12;
    slot.cmd = GPIO_NUM_16;
    slot.d0 = GPIO_NUM_14;
    slot.d1 = GPIO_NUM_17;
    slot.d2 = GPIO_NUM_21;
    slot.d3 = GPIO_NUM_18;
    slot.width = 4;
    slot.flags |= SDMMC_SLOT_FLAG_INTERNAL_PULLUP;
    esp_vfs_fat_sdmmc_mount_config_t mc = {
        .format_if_mount_failed = false,
        // max_files mic + FF_MAX_SS=512 (CONFIG_FATFS_SECTOR_512 + CONFIG_WL_SECTOR_SIZE_512):
        // contextul VFS/FATFS cere ~2 KB in loc de ~20 KB
        .max_files = 3,
        .allocation_unit_size = 16 * 1024,
    };
    sdmmc_card_t *card = NULL;
    esp_err_t e = esp_vfs_fat_sdmmc_mount(SD_MOUNT, &host, &slot, &mc, &card);
    if (e != ESP_OK) {
        s_sd_err = (int)e;
        ESP_LOGW(TAG, "SD/FATFS mount err %d", (int)e);
        return false;
    }
    if (!card || card->csd.capacity <= 0) {
        s_sd_err = -999;
        ESP_LOGW(TAG, "SD card fara capacitate");
        return false;
    }
    s_sd_card = card;
    s_sd_ok = true;
    s_sd_err = 0;
    ESP_LOGI(TAG, "SD OK: %d sectoare x %d B (FATFS /sdcard)", card->csd.capacity, card->csd.sector_size);
    return true;
}

bool eem_sd_ensure_locked(void) { return sd_ensure_locked(); }

// Remonta FATFS de la zero (dupa ce unitatea a scris pe card prin MSC, cache-ul FatFs
// din ESP ar fi invechit). Se apeleaza doar cand unitatea nu citeste/scrie MSC.
bool eem_sd_reload(void)
{
    if (!s_sd_mtx) eem_sd_init();
    if (!s_sd_mtx) return false;
    eem_sd_lock();
    if (s_sd_card) {
        esp_err_t e = esp_vfs_fat_sdcard_unmount(SD_MOUNT, s_sd_card);
        if (e != ESP_OK) ESP_LOGW(TAG, "SD unmount err %d", (int)e);
        s_sd_card = NULL;
        s_sd_ok = false;
    }
    s_sd_tried = false;
    bool ok = sd_ensure_locked();
    eem_sd_unlock();
    return ok;
}

static bool sd_ensure(void)
{
    eem_sd_lock();
    bool ok = sd_ensure_locked();
    eem_sd_unlock();
    return ok;
}

static void msc_wait_cbw(uint8_t rhport)
{
    s_msc_state = 0;
    if (!s_msc_out || s_msc_out_armed) return;
    s_msc_out_armed = usbd_edpt_xfer(rhport, s_msc_out, s_cbw, sizeof s_cbw, false) ? 1 : 0;
}
static void msc_bot_reset(void)
{
    s_msc_state = 0;
    s_msc_total = s_msc_done = s_msc_residue = 0;
    s_msc_small = false;
    s_sense_key = s_asc = 0;
}
static void msc_send_csw(uint8_t rhport)
{
    uint32_t residue = s_msc_residue;
    memcpy(s_csw, "USBS", 4);
    s_csw[4] = (uint8_t)(s_msc_tag); s_csw[5] = (uint8_t)(s_msc_tag >> 8);
    s_csw[6] = (uint8_t)(s_msc_tag >> 16); s_csw[7] = (uint8_t)(s_msc_tag >> 24);
    s_csw[8] = (uint8_t)(residue); s_csw[9] = (uint8_t)(residue >> 8);
    s_csw[10] = (uint8_t)(residue >> 16); s_csw[11] = (uint8_t)(residue >> 24);
    s_csw[12] = s_msc_status;
    s_msc_state = 3;
    usbd_edpt_xfer(rhport, s_msc_in, s_csw, sizeof s_csw, false);
}

static void msc_start_in(uint8_t rhport)
{
    if (s_msc_done >= s_msc_total) { msc_send_csw(rhport); return; }
    uint32_t chunk;
    if (s_msc_small) {
        chunk = s_msc_total - s_msc_done;
        if (chunk > 512) chunk = 512;
        s_msc_state = 1;
        usbd_edpt_xfer(rhport, s_msc_in, s_msc_data + s_msc_done, (uint16_t)chunk, false);
    } else {
        uint32_t left = s_msc_total - s_msc_done;
        chunk = left > MSC_BUF ? MSC_BUF : left;
        uint32_t sectors = (chunk + 511) / 512;
        if (!s_sd_ok || s_msc_lba + sectors > (uint32_t)s_sd_card->csd.capacity) {
            s_msc_status = 1; s_sense_key = 5; s_asc = 0x21;
            msc_send_csw(rhport); return;
        }
        eem_sd_lock();
        esp_err_t e = sdmmc_read_sectors(s_sd_card, s_msc_buf, s_msc_lba, sectors);
        eem_sd_unlock();
        if (e != ESP_OK) {
            ESP_LOGW(TAG, "SD read %u+%u err %d", (unsigned)s_msc_lba, (unsigned)sectors, (int)e);
            s_msc_status = 1; s_sense_key = 3; s_asc = 0x11;
            msc_send_csw(rhport); return;
        }
        s_msc_lba += sectors;
        s_msc_state = 1;
        usbd_edpt_xfer(rhport, s_msc_in, s_msc_buf, (uint16_t)chunk, false);
    }
}

static void msc_start_out(uint8_t rhport)
{
    if (s_msc_done >= s_msc_total) { msc_send_csw(rhport); return; }
    uint32_t chunk = s_msc_total - s_msc_done;
    if (chunk > MSC_BUF) chunk = MSC_BUF;
    s_msc_state = 2;
    usbd_edpt_xfer(rhport, s_msc_out, s_msc_buf, (uint16_t)chunk, false);
}

static void msc_small_reply(uint8_t rhport, uint32_t have)
{
    uint32_t len = s_msc_want;
    if (len > have) len = have;
    if (len > 512) len = 512;
    s_msc_small = true; s_msc_total = len; s_msc_done = 0;
    s_msc_residue = s_msc_want > len ? s_msc_want - len : 0;
    msc_start_in(rhport);
}

static void msc_command(uint8_t rhport, uint32_t n)
{
    s_msc_raw++;
    if (n < 31 || memcmp(s_cbw, "USBC", 4) != 0) {
        if (s_msc_raw <= 8)
            ESP_LOGW(TAG, "MSC CBW invalid n=%u sig=%02x%02x%02x%02x", (unsigned)n, s_cbw[0], s_cbw[1], s_cbw[2], s_cbw[3]);
        msc_wait_cbw(rhport);
        return;
    }
    s_msc_tag = s_cbw[4] | (s_cbw[5] << 8) | (s_cbw[6] << 16) | ((uint32_t)s_cbw[7] << 24);
    s_msc_want = s_cbw[8] | (s_cbw[9] << 8) | (s_cbw[10] << 16) | ((uint32_t)s_cbw[11] << 24);
    bool dir_in = (s_cbw[12] & 0x80) != 0;
    uint8_t op = s_cbw[15], status = 0;
    s_msc_cmds++;
    if (s_msc_cmds <= 8)
        ESP_LOGI(TAG, "MSC #%u op=%02x len=%u %s", (unsigned)s_msc_cmds, op, (unsigned)s_msc_want, dir_in ? "in" : "out");
    uint32_t have = 0;
    s_msc_status = 0; s_msc_residue = 0;
    memset(s_msc_data, 0, sizeof s_msc_data);
    switch (op) {
    case 0x12: {                                 // INQUIRY
        uint8_t evpd = s_cbw[16] & 1;
        if (evpd) {
            uint8_t page = s_cbw[17];
            if (page == 0x00) { s_msc_data[1]=0; s_msc_data[3]=3; s_msc_data[4]=0x00; s_msc_data[5]=0x80; s_msc_data[6]=0x83; have=7; }
            else if (page == 0x80) { const char *sn="0001"; s_msc_data[1]=0x80; s_msc_data[3]=(uint8_t)strlen(sn); memcpy(s_msc_data+4,sn,strlen(sn)); have=4+strlen(sn); }
            else if (page == 0x83) { s_msc_data[1]=0x83; s_msc_data[3]=4; s_msc_data[4]=0x01; s_msc_data[5]=0x01; s_msc_data[6]=0x00; s_msc_data[7]=0x01; have=8; }
            else { status = 1; s_sense_key=5; s_asc=0x24; }
        } else {
            s_msc_data[0] = 0x00;                // direct access block device
            s_msc_data[1] = 0x80;                // amovibil
            s_msc_data[2] = 0x02;                // SCSI-2 (compat unitate)
            s_msc_data[3] = 0x02;
            s_msc_data[4] = 31;
            memcpy(s_msc_data + 8, "SMEG    ", 8);
            memcpy(s_msc_data + 16, "SD Card         ", 16);
            memcpy(s_msc_data + 32, "0001", 4);
            have = 36;
        }
        break;
    }
    case 0x03:                                   // REQUEST SENSE
        s_msc_data[0] = 0x70; s_msc_data[2] = s_sense_key; s_msc_data[7] = 10; s_msc_data[12] = s_asc;
        s_sense_key = s_asc = 0;
        have = 18; break;
    case 0x1A: {                                 // MODE SENSE(6)
        s_msc_data[0] = 3; have = 4;
        uint8_t page = s_cbw[17] & 0x3F;
        if (page == 0x3F) { have = 4; }
        break;
    }
    case 0x5A: s_msc_data[1] = 6; have = 8; break;           // MODE SENSE(10)
    case 0x1E: case 0x1B: case 0x2F: case 0x35: case 0x91: break; // PREVENT / START STOP / VERIFY / SYNC(10/16)
    case 0x00:                                   // TEST UNIT READY
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; }
        break;
    case 0x23: {                                 // READ FORMAT CAPACITIES (Windows, discuri amovibile)
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; break; }
        uint32_t blocks = (uint32_t)s_sd_card->csd.capacity;
        s_msc_data[3] = 8;
        s_msc_data[4] = blocks >> 24; s_msc_data[5] = blocks >> 16; s_msc_data[6] = blocks >> 8; s_msc_data[7] = blocks;
        s_msc_data[8] = 0x02;                    // mediu formatat
        s_msc_data[10] = 0x02;                   // 512 B/sector
        have = 12; break;
    }
    case 0x25: {                                 // READ CAPACITY(10)
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; break; }
        uint32_t last = (uint32_t)s_sd_card->csd.capacity - 1;
        s_msc_data[0] = last >> 24; s_msc_data[1] = last >> 16; s_msc_data[2] = last >> 8; s_msc_data[3] = last;
        s_msc_data[4] = 0; s_msc_data[5] = 0; s_msc_data[6] = 0x02; s_msc_data[7] = 0;
        have = 8; break;
    }
    case 0x9E: {                                 // SERVICE ACTION IN(16) / READ CAPACITY(16)
        if ((s_cbw[16] & 0x1F) != 0x10) { status = 1; s_sense_key = 5; s_asc = 0x20; break; }
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; break; }
        uint64_t last = (uint64_t)((uint32_t)s_sd_card->csd.capacity - 1);
        for (int i = 0; i < 8; i++) s_msc_data[i] = (uint8_t)(last >> (56 - 8 * i));
        s_msc_data[8] = 0; s_msc_data[9] = 0; s_msc_data[10] = 0x02; s_msc_data[11] = 0;
        have = 32; break;
    }
    case 0xA0: {                                 // REPORT LUNS
        memset(s_msc_data, 0, 16);
        s_msc_data[3] = 8;                       // LUN list length = 8
        have = 16; break;
    }
    case 0x28: case 0xA8: case 0x88: {           // READ(10)/(12)/(16)
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; break; }
        uint32_t lba = (op == 0x88) ? be32(s_cbw + 21) : be32(s_cbw + 17);
        uint32_t cnt;
        if (op == 0x28) cnt = ((uint32_t)s_cbw[22] << 8) | s_cbw[23];
        else if (op == 0xA8) cnt = be32(s_cbw + 21);
        else cnt = be32(s_cbw + 25);
        if (cnt == 0 || lba + cnt > (uint32_t)s_sd_card->csd.capacity) { status = 1; s_sense_key = 5; s_asc = 0x21; break; }
        uint32_t total = cnt * 512;
        if (s_msc_want && s_msc_want < total) total = s_msc_want;
        s_msc_small = false; s_msc_is_read = true; s_msc_lba = lba; s_msc_blocks = cnt;
        s_msc_total = total; s_msc_done = 0;
        s_msc_residue = s_msc_want > total ? s_msc_want - total : 0;
        if (s_msc_total == 0) { msc_send_csw(rhport); return; }
        msc_start_in(rhport); return;
    }
    case 0x2A: case 0xAA: case 0x8A: {           // WRITE(10)/(12)/(16)
        if (!sd_ensure()) { status = 1; s_sense_key = 2; s_asc = 0x3A; break; }
        if (!dir_in) {
            uint32_t lba = (op == 0x8A) ? be32(s_cbw + 21) : be32(s_cbw + 17);
            uint32_t cnt;
            if (op == 0x2A) cnt = ((uint32_t)s_cbw[22] << 8) | s_cbw[23];
            else if (op == 0xAA) cnt = be32(s_cbw + 21);
            else cnt = be32(s_cbw + 25);
            if (cnt == 0 || lba + cnt > (uint32_t)s_sd_card->csd.capacity) { status = 1; s_sense_key = 5; s_asc = 0x21; break; }
            uint32_t total = cnt * 512;
            if (s_msc_want < total) total = s_msc_want;
            s_msc_small = false; s_msc_is_read = false; s_msc_lba = lba; s_msc_blocks = cnt;
            s_msc_total = total; s_msc_done = 0; s_msc_residue = 0;
            if (s_msc_total == 0) { msc_send_csw(rhport); return; }
            msc_start_out(rhport); return;
        }
        status = 1; s_sense_key = 5; s_asc = 0x24; break;
    }
    default:
        status = 1; s_sense_key = 5; s_asc = 0x20; break;
    }
    if (status) {
        s_msc_status = status;
        s_msc_total = 0; s_msc_done = 0;
        s_msc_residue = s_msc_want;
        ESP_LOGW(TAG, "MSC op=%02x esuat sk=%u asc=%02x", op, s_sense_key, s_asc);
        if (s_msc_want && dir_in) {              // host asteapta date: pachet gol, apoi CSW
            s_msc_small = true; s_msc_state = 1;
            usbd_edpt_xfer(rhport, s_msc_in, s_msc_data, 0, false);
        } else if (s_msc_want) {                 // host trimite date: le aruncam, apoi CSW
            s_msc_small = true; s_msc_total = s_msc_want;
            msc_start_out(rhport);
        } else {
            msc_send_csw(rhport);
        }
        return;
    }
    if (s_msc_want == 0 || have == 0) {
        s_msc_total = 0; s_msc_done = 0; s_msc_residue = 0;
        if (!dir_in && s_msc_want > 0) {
            // comanda fara date dar host trimite date: primim si aruncam
            s_msc_small = true; s_msc_is_read = false; s_msc_total = s_msc_want; s_msc_done = 0;
            msc_start_out(rhport); return;
        }
        msc_send_csw(rhport);
        return;
    }
    if (dir_in) { msc_small_reply(rhport, have); return; }
    s_msc_total = 0; s_msc_done = 0; s_msc_residue = s_msc_want;
    msc_send_csw(rhport);
}

static void msc_xfer(uint8_t rhport, uint8_t ep, xfer_result_t res, uint32_t n)
{
    if (s_msc_state == 0 && ep == s_msc_out) {
        s_msc_out_armed = 0;
        if (res == XFER_RESULT_SUCCESS) msc_command(rhport, n); else msc_wait_cbw(rhport);
    } else if (s_msc_state == 1 && ep == s_msc_in) {
        if (res != XFER_RESULT_SUCCESS) { s_msc_status = 1; s_msc_residue = s_msc_want; msc_send_csw(rhport); return; }
        s_msc_done += n;
        if (s_msc_done < s_msc_total) msc_start_in(rhport); else msc_send_csw(rhport);
    } else if (s_msc_state == 2 && ep == s_msc_out) {
        if (res != XFER_RESULT_SUCCESS) { s_msc_status = 1; s_msc_residue = s_msc_want; msc_send_csw(rhport); return; }
        if (!s_msc_small) {
            uint32_t sectors = n / 512;          // blocuri intregi; un rest = transfer scurt de la host
            if (n % 512 || s_msc_lba + sectors > (uint32_t)s_sd_card->csd.capacity) { s_msc_status = 1; s_sense_key = 5; s_asc = 0x21; msc_send_csw(rhport); return; }
            if (sectors) {
                eem_sd_lock();
                esp_err_t e = sdmmc_write_sectors(s_sd_card, s_msc_buf, s_msc_lba, sectors);
                eem_sd_unlock();
                if (e != ESP_OK) { ESP_LOGW(TAG, "SD write %u+%u err %d", (unsigned)s_msc_lba, (unsigned)sectors, (int)e); s_msc_status = 1; s_sense_key = 3; s_asc = 0x0C; msc_send_csw(rhport); return; }
                s_msc_lba += sectors;
            }
        }
        s_msc_done += n;
        if (s_msc_done < s_msc_total) msc_start_out(rhport); else msc_send_csw(rhport);
    } else if (s_msc_state == 3 && ep == s_msc_in) {
        msc_wait_cbw(rhport);
    }
}

static uint16_t d_open(uint8_t rhport, tusb_desc_interface_t const *itf, uint16_t max_len)
{
    if (itf->bInterfaceClass == 0x08) {
        s_msc_itf = itf->bInterfaceNumber;
        s_msc_opened = 1;
        uint16_t len = sizeof(tusb_desc_interface_t) + 2 * sizeof(tusb_desc_endpoint_t);
        if (max_len < len) return 0;
        if (!usbd_open_edpt_pair(rhport, tu_desc_next(itf), 2, TUSB_XFER_BULK, &s_msc_out, &s_msc_in)) return 0;
        msc_wait_cbw(rhport);
        ESP_LOGI(TAG, "stick gol deschis");
        return len;
    }
    if (itf->bInterfaceClass != 0x02 || itf->bInterfaceSubClass != 0x0C || itf->bInterfaceProtocol != 0x07) return 0;
    s_eem_itf = itf->bInterfaceNumber;
    uint16_t drv_len = sizeof(tusb_desc_interface_t) + 2 * sizeof(tusb_desc_endpoint_t);
    if (max_len < drv_len) return 0;
    if (!usbd_open_edpt_pair(rhport, tu_desc_next(itf), 2, TUSB_XFER_BULK, &s_ep_out, &s_ep_in)) return 0;
    s_head = s_tail = 0;
    s_tx_busy = false;
    s_mounted = true;
    if (!usbd_edpt_xfer(rhport, s_ep_out, s_rx_buf, sizeof s_rx_buf, false))
        ESP_LOGE(TAG, "EEM rx arm FAILED");
    ESP_LOGI(TAG, "EEM deschis: out=0x%02x in=0x%02x", s_ep_out, s_ep_in);
    return drv_len;
}

static bool d_control(uint8_t rhport, uint8_t stage, tusb_control_request_t const *req)
{
    if (stage != CONTROL_STAGE_SETUP) {
        if (stage == CONTROL_STAGE_ACK && req->bmRequestType_bit.type == TUSB_REQ_TYPE_CLASS &&
            req->bmRequestType_bit.recipient == TUSB_REQ_RCPT_INTERFACE &&
            (uint8_t)tu_u16_low(req->wIndex) == s_msc_itf && req->bRequest == 0xFF) {
            msc_bot_reset();
            msc_wait_cbw(rhport);
        }
        return true;
    }
    uint8_t type = req->bmRequestType_bit.type;
    uint8_t rcpt = req->bmRequestType_bit.recipient;
    if (type == TUSB_REQ_TYPE_STANDARD) {
        if (rcpt == TUSB_REQ_RCPT_INTERFACE) {
            if (req->bRequest == TUSB_REQ_SET_INTERFACE) {
                ESP_LOGI(TAG, "SET_INTERFACE itf=%u alt=%u", (unsigned)tu_u16_low(req->wIndex), (unsigned)req->wValue);
                return tud_control_status(rhport, req);
            }
            if (req->bRequest == TUSB_REQ_GET_INTERFACE) {
                static uint8_t alt = 0;
                return tud_control_xfer(rhport, req, &alt, 1);
            }
            if (req->bRequest == TUSB_REQ_GET_STATUS) {
                uint16_t st = 0;
                return tud_control_xfer(rhport, req, &st, 2);
            }
            return false;
        }
        if (rcpt == TUSB_REQ_RCPT_ENDPOINT) {
            uint8_t ep = (uint8_t)tu_u16_low(req->wIndex);
            if (req->bRequest == TUSB_REQ_CLEAR_FEATURE && req->wValue == TUSB_REQ_FEATURE_EDPT_HALT) {
                ESP_LOGI(TAG, "CLEAR_HALT ep=0x%02x state=%u", ep, s_msc_state);
                if (ep == s_msc_out && s_msc_state == 0) msc_wait_cbw(rhport);
                else if (ep == s_msc_in && s_msc_state == 3) usbd_edpt_xfer(rhport, s_msc_in, s_csw, sizeof s_csw, false);
                return true;
            }
            if (req->bRequest == TUSB_REQ_SET_FEATURE) return true;
            return false;
        }
        return false;
    }
    if (type == TUSB_REQ_TYPE_CLASS && rcpt == TUSB_REQ_RCPT_INTERFACE) {
        uint8_t itf = (uint8_t)tu_u16_low(req->wIndex);
        if (itf != s_msc_itf) return false;
        if (req->bRequest == 0xFE) {          // Get Max LUN
            static uint8_t lun = 0;
            return tud_control_xfer(rhport, req, &lun, 1);
        }
        if (req->bRequest == 0xFF) {          // Bulk-Only Mass Storage Reset
            ESP_LOGI(TAG, "BOT reset");
            msc_bot_reset();
            msc_wait_cbw(rhport);
            return tud_control_status(rhport, req);
        }
    }
    ESP_LOGW(TAG, "control necunoscut type=%u rcpt=%u req=0x%02x", type, rcpt, req->bRequest);
    return false;
}

static bool d_xfer(uint8_t rhport, uint8_t ep, xfer_result_t res, uint32_t n)
{
    if (ep && (ep == s_msc_in || ep == s_msc_out)) { msc_xfer(rhport, ep, res, n); return true; }
    if (ep == s_ep_out && ep) {
        if (res == XFER_RESULT_SUCCESS && n) rx_parse(s_rx_buf, n);
        if (!usbd_edpt_xfer(rhport, s_ep_out, s_rx_buf, sizeof s_rx_buf, false))
            ESP_LOGE(TAG, "EEM rx re-arm FAILED (res=%d n=%u)", (int)res, (unsigned)n);
    } else if (ep == s_ep_in && ep) {
        if (s_inflight == 1 && s_tail != s_head) {
            s_tail++;
        }
        s_inflight = 0;
        s_tx_busy = false;
        tx_pump(NULL);
    }
    return true;
}

static const usbd_class_driver_t s_driver = {
    .name = "EEM",
    .init = d_init, .deinit = d_deinit, .reset = d_reset, .open = d_open,
    .control_xfer_cb = d_control, .xfer_cb = d_xfer, .xfer_isr = NULL, .sof = NULL,
};

usbd_class_driver_t const *usbd_app_driver_get_cb(uint8_t *driver_count)
{
    *driver_count = 1;
    return &s_driver;
}

// ---------------- netif ----------------
typedef struct { esp_netif_driver_base_t base; } eem_drv_t;
static eem_drv_t s_drv;

static esp_err_t post_attach(esp_netif_t *n, esp_netif_iodriver_handle h)
{
    eem_drv_t *d = (eem_drv_t *)h;
    d->base.netif = n;
    esp_netif_driver_ifconfig_t ifc = {
        .handle = d,
        .transmit = eem_transmit_wrap,
        .driver_free_rx_buffer = eem_free_rx,
    };
    return esp_netif_set_driver_config(n, &ifc);
}

static const esp_netif_ip_info_t s_ip = {
    .ip      = { .addr = ESP_IP4TOADDR(192, 168, 0, 2) },
    .netmask = { .addr = ESP_IP4TOADDR(255, 255, 255, 252) },
    .gw      = { .addr = ESP_IP4TOADDR(192, 168, 0, 1) },
};

// ---------------- HTTP :8080 ----------------
// pagina noastra (make_page.py o genereaza din unit.html)
extern const char PAGE[] asm("_binary_our_html_start");
extern const char PAGE_END[] asm("_binary_our_html_end");
extern const char DIAG[] asm("_binary_diag_html_start");
extern const char DIAG_END[] asm("_binary_diag_html_end");

static void log_req(httpd_req_t *req)
{
    s_http++;
    s_last_http_us = esp_timer_get_time();
    char host[48] = "";
    httpd_req_get_hdr_value_str(req, "Host", host, sizeof host);
    ESP_LOGD(TAG, "HTTP %s host=%s", req->uri, host);
}

// ca psakey.conf: pagina originala (fisier local) cere de la pms-onboard.mpsa.com, deci are nevoie de CORS
static void cors(httpd_req_t *req)
{
    httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
}
static esp_err_t h_index(httpd_req_t *req)
{
    log_req(req);
    cors(req);
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_send(req, PAGE, PAGE_END - PAGE - 1);
}

static esp_err_t h_diag(httpd_req_t *req)
{
    log_req(req);
    cors(req);
    httpd_resp_set_type(req, "text/html; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    return httpd_resp_send(req, DIAG, DIAG_END - DIAG - 1);
}

// adrese necunoscute: doar notate in log, fara pagina intreaga (unitatea are memorie putina)
static esp_err_t h_404(httpd_req_t *req)
{
    log_req(req);
    httpd_resp_set_status(req, "404 Not Found");
    httpd_resp_set_type(req, "text/plain");
    return httpd_resp_sendstr(req, "nu exista");
}
static esp_err_t h_res(httpd_req_t *req)
{
    log_req(req);
    cors(req);
    httpd_resp_set_type(req, "application/json");
    return httpd_resp_sendstr(req, "{\"href\":[],\"main\":\"/index.html\"}");
}

static esp_err_t h_js(httpd_req_t *req)
{
    log_req(req);
    cors(req);
    httpd_resp_set_type(req, "application/javascript");
    return httpd_resp_sendstr(req, "/* core */");
}

static esp_err_t h_phone(httpd_req_t *req)
{
    s_http++;
    s_last_http_us = esp_timer_get_time();
    char *data = malloc(BLE_MAIN_MAX);
    char *out = malloc(1024);
    if (!data || !out) { free(data); free(out); httpd_resp_set_status(req, "500 Internal Server Error"); return httpd_resp_sendstr(req, "no mem"); }
    size_t n = ble_srv_get_public(data, BLE_MAIN_MAX);
    const char *payload = (n > 0 && data[0] == '{') ? data : "null";
    int len = snprintf(out, 1024, "{\"ble\":%d,\"count\":%u,\"age_ms\":%u,\"data\":%s}",
                       ble_srv_connected() ? 1 : 0, (unsigned)ble_srv_count(), (unsigned)ble_srv_age_ms(), payload);
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    cors(req);
    esp_err_t r = httpd_resp_send(req, out, len);
    free(out); free(data);
    return r;
}

// ---------------- API compatibil cu Bridge (pagina sta pe unitate), din cache-ul BLE ----------------
// textele notificarilor se dau doar unitatii (capatul USB), nu si clientilor de pe WiFi
static bool from_unit(httpd_req_t *req)
{
    struct sockaddr_storage a;
    socklen_t l = sizeof a;
    char ip[48] = "";
    if (getpeername(httpd_req_to_sockfd(req), (struct sockaddr *)&a, &l) != 0) return false;
    if (a.ss_family == AF_INET) inet_ntop(AF_INET, &((struct sockaddr_in *)&a)->sin_addr, ip, sizeof ip);
    else inet_ntop(AF_INET6, &((struct sockaddr_in6 *)&a)->sin6_addr, ip, sizeof ip);
    const char *p = strrchr(ip, ':');          // ::ffff:192.168.0.1
    return strcmp(p ? p + 1 : ip, "192.168.0.1") == 0;
}

// JSON-ul principal primit prin BLE e limitat la 2800 B (LATEST_MAIN_MAX); nu mai alocam 8 KB degeaba
static cJSON *ble_root(void)
{
    char *d = malloc(BLE_MAIN_MAX);
    if (!d) return NULL;
    size_t n = ble_srv_get_data(d, BLE_MAIN_MAX);
    cJSON *r = (n > 0 && ble_srv_age_ms() < 20000) ? cJSON_Parse(d) : NULL;   // date vechi = offline
    free(d);
    return r;
}

// nume de functie simplu; iar un site http deschis in browserul unitatii (are Referer) nu primeste JSONP
static bool jsonp_allowed(httpd_req_t *req, const char *cb)
{
    for (const char *p = cb; *p; p++)
        if (!isalnum((unsigned char)*p) && *p != '_') return false;
    char ref[8] = "";
    httpd_req_get_hdr_value_str(req, "Referer", ref, sizeof ref);
    return strncmp(ref, "http", 4) != 0;
}

static esp_err_t send_json_text(httpd_req_t *req, const char *s)
{
    httpd_resp_set_type(req, "application/json; charset=utf-8");
    httpd_resp_set_hdr(req, "Cache-Control", "no-store");
    cors(req);
    // JSONP pentru pagina file:// de pe unitate: cb("<json ca text>"), ca la Bridge
    char q[160], cb[24] = "";
    if (httpd_req_get_url_query_str(req, q, sizeof q) == ESP_OK) httpd_query_key_value(q, "cb", cb, sizeof cb);
    if (cb[0] && jsonp_allowed(req, cb)) {
        httpd_resp_set_type(req, "application/javascript; charset=utf-8");
        httpd_resp_sendstr_chunk(req, cb);
        httpd_resp_sendstr_chunk(req, "(\"");
        const unsigned char *p = (const unsigned char *)(s ? s : "{}");
        char buf[256];
        int o = 0;
        for (;; p++) {
            unsigned char c = *p;
            if (c == 0 || o > 240) {
                if (o) { buf[o] = 0; httpd_resp_sendstr_chunk(req, buf); o = 0; }
                if (c == 0) break;
            }
            if (c == '"' || c == '\\') { buf[o++] = '\\'; buf[o++] = (char)c; }
            else if (c == '\n') { buf[o++] = '\\'; buf[o++] = 'n'; }
            else if (c == '\r') { buf[o++] = '\\'; buf[o++] = 'r'; }
            else if (c == '\t') { buf[o++] = '\\'; buf[o++] = 't'; }
            else if (c < 0x20) { }
            else buf[o++] = (char)c;
        }
        httpd_resp_sendstr_chunk(req, "\");");
        return httpd_resp_sendstr_chunk(req, NULL);
    }
    return httpd_resp_sendstr(req, s ? s : "{}");
}

static esp_err_t send_json(httpd_req_t *req, cJSON *o)
{
    char *s = o ? cJSON_PrintUnformatted(o) : NULL;
    cJSON_Delete(o);
    esp_err_t e = send_json_text(req, s ? s : "{}");
    cJSON_free(s);
    return e;
}

static esp_err_t offline(httpd_req_t *req)
{
    httpd_resp_set_status(req, "503 Service Unavailable");
    cors(req);
    return httpd_resp_sendstr(req, "fara date BLE");
}

static int query_int(httpd_req_t *req, const char *key, int def)
{
    char q[128], v[16];
    if (httpd_req_get_url_query_str(req, q, sizeof q) != ESP_OK) return def;
    return httpd_query_key_value(q, key, v, sizeof v) == ESP_OK ? atoi(v) : def;
}

static void copy_item(cJSON *dst, cJSON *src, const char *key)
{
    cJSON *v = cJSON_GetObjectItem(src, key);
    if (v) cJSON_AddItemToObject(dst, key, cJSON_Duplicate(v, true));
}

static esp_err_t h_status(httpd_req_t *req)
{
    cJSON *r = ble_root();
    if (!r) return offline(req);
    cJSON *o = cJSON_CreateObject();
    copy_item(o, r, "battery"); copy_item(o, r, "charging"); copy_item(o, r, "signal");
    cJSON_Delete(r);
    return send_json(req, o);
}

// comenzi de navigare: pagina le confirma cu /api/ack?id=; Bridge le retrimite prin BLE
// pana le primeste ack-ul lui, asa ca le filtrăm aici dupa id.
static uint32_t s_acked[32];
static int s_acked_n;
static bool was_acked(int id)
{
    for (int i = 0; i < s_acked_n; i++) if ((int)s_acked[i] == id) return true;
    return false;
}
static void mark_acked(int id)
{
    if (id < 0 || was_acked(id)) return;
    if (s_acked_n >= (int)(sizeof s_acked / sizeof s_acked[0])) {
        memmove(s_acked, s_acked + 1, sizeof(s_acked) - sizeof(s_acked[0]));
        s_acked_n = (int)(sizeof s_acked / sizeof s_acked[0]) - 1;
    }
    s_acked[s_acked_n++] = (uint32_t)id;
}

static esp_err_t h_notifications(httpd_req_t *req)
{
    cJSON *r = ble_root();
    if (!r) return offline(req);
    int last = query_int(req, "l", -1);
    cJSON *n = cJSON_GetObjectItem(r, "notif");
    cJSON *o = cJSON_CreateObject();
    copy_item(o, r, "battery"); copy_item(o, r, "charging"); copy_item(o, r, "signal");
    copy_item(o, n, "enabled"); copy_item(o, n, "v"); copy_item(o, n, "count"); copy_item(o, n, "ls");
    cJSON *ls = cJSON_GetObjectItem(n, "ls");
    if (last >= 0 && ls && ls->valueint > last && from_unit(req)) copy_item(o, n, "nw");
    if (from_unit(req)) {
        cJSON *cmds = cJSON_GetObjectItem(r, "cmds");
        if (cmds && cJSON_IsArray(cmds)) {
            cJSON *arr = cJSON_CreateArray();
            cJSON *it;
            cJSON_ArrayForEach(it, cmds) {
                cJSON *v = cJSON_GetObjectItem(it, "id");
                if (v && cJSON_IsNumber(v) && !was_acked(v->valueint))
                    cJSON_AddItemToArray(arr, cJSON_Duplicate(it, true));
            }
            cJSON_AddItemToObject(o, "cmd", arr);
        }
    }
    cJSON_Delete(r);
    return send_json(req, o);
}

static esp_err_t h_ack(httpd_req_t *req)
{
    log_req(req);
    int id = query_int(req, "id", -1);
    if (id >= 0) mark_acked(id);
    return send_json(req, cJSON_CreateObject());
}

// notificari complete: sunt in coada lui s_latest (ble_srv, zero buffer static suplimentar);
// le copiem temporar pe heap doar cat servim cererea, apoi free
static char *notif_full_copy(void)
{
    uint32_t v = 0;
    char *buf = malloc(5633);
    if (!buf) return NULL;
    size_t n = ble_srv_get_nfull(buf, 5633, &v);
    if (n < 8 || !v) { free(buf); return NULL; }
    return buf;
}

static esp_err_t h_notifs(httpd_req_t *req)
{
    if (!from_unit(req)) { httpd_resp_set_status(req, "403 Forbidden"); return httpd_resp_sendstr(req, "doar unitatea"); }
    char *full = notif_full_copy();
    if (full) {
        esp_err_t e = send_json_text(req, full);
        free(full);
        return e;
    }
    cJSON *r = ble_root();
    if (!r) return offline(req);
    cJSON *items = cJSON_DetachItemFromObject(cJSON_GetObjectItem(r, "list"), "items");
    if (!items) items = cJSON_CreateArray();
    cJSON_Delete(r);
    cJSON *o = cJSON_CreateObject();
    cJSON_AddNumberToObject(o, "tot", cJSON_GetArraySize(items));
    cJSON_AddNumberToObject(o, "off", 0);
    cJSON_AddItemToObject(o, "items", items);
    return send_json(req, o);
}

// gaseste obiectul {"id":<id>,...} in lista completa nfull si il termina in loc (full e copia noastra pe heap)
static char *nfull_find_item(char *full, int id)
{
    if (!full || id < 0) return NULL;
    char *p = strstr(full, "\"items\":[");
    if (!p) return NULL;
    p += 9;
    while (*p) {
        while (*p == ' ' || *p == ',' || *p == '\n' || *p == '\r') p++;
        if (*p != '{') break;
        char *start = p;
        int depth = 0; bool str = false; int obj_id = -1;
        for (; *p; p++) {
            char c = *p;
            if (str) {
                if (c == '\\' && p[1]) { p++; continue; }
                if (c == '"') str = false;
            } else {
                if (c == '"') {
                    if (depth == 1 && strncmp(p, "\"id\"", 4) == 0) {
                        const char *q = p + 4;
                        while (*q == ' ' || *q == '\t') q++;
                        if (*q == ':') {
                            q++;
                            while (*q == ' ' || *q == '\t') q++;
                            obj_id = (int)strtol(q, NULL, 10);
                        }
                    }
                    str = true;
                } else if (c == '{') depth++;
                else if (c == '}') { depth--; if (depth == 0) { p++; break; } }
            }
        }
        if (obj_id == id) { *p = 0; return start; }
        if (*p == 0) break;
    }
    return NULL;
}

static esp_err_t h_notif(httpd_req_t *req)
{
    if (!from_unit(req)) { httpd_resp_set_status(req, "403 Forbidden"); return httpd_resp_sendstr(req, "doar unitatea"); }
    int id = query_int(req, "id", -1);
    // intai in lista completa (nfull) - acolo sunt toate notificarile, nu doar primele 5 din JSON-ul principal
    char *full = notif_full_copy();
    if (full) {
        char *fit = nfull_find_item(full, id);
        if (fit) {
            esp_err_t e = send_json_text(req, fit);
            free(full);
            return e;
        }
        free(full);
    }
    cJSON *r = ble_root();
    if (!r) return offline(req);
    cJSON *o = NULL, *it;
    cJSON_ArrayForEach(it, cJSON_GetObjectItem(cJSON_GetObjectItem(r, "list"), "items")) {
        cJSON *v = cJSON_GetObjectItem(it, "id");
        if (v && v->valueint == id) { o = cJSON_Duplicate(it, true); break; }
    }
    cJSON_Delete(r);
    if (!o) { o = cJSON_CreateObject(); cJSON_AddNumberToObject(o, "gone", 1); }
    return send_json(req, o);
}

// restul endpoint-urilor Bridge (viewport, report, nmea, place, icon64): raspuns gol
static esp_err_t h_empty(httpd_req_t *req) { log_req(req); return send_json(req, cJSON_CreateObject()); }

static esp_err_t h_pageinfo(httpd_req_t *req)
{
    log_req(req);
    cJSON *o = cJSON_CreateObject();
    cJSON_AddNumberToObject(o, "build", UNIT_PAGE_BUILD);
    cJSON_AddStringToObject(o, "url", "/unit.html");
    cJSON_AddBoolToObject(o, "serve", 0);
    return send_json(req, o);
}

static void web_start(void)
{
    httpd_config_t c = HTTPD_DEFAULT_CONFIG();
    c.server_port = 8080;
    c.ctrl_port = 32770;
    c.max_uri_handlers = 20;
    c.stack_size = 8192;
    c.uri_match_fn = httpd_uri_match_wildcard;
    c.lru_purge_enable = true;
    c.max_open_sockets = 8;          // serverul de pe :80 consuma si el din limita lwIP
    httpd_handle_t srv;
    if (httpd_start(&srv, &c) != ESP_OK) { ESP_LOGE(TAG, "httpd 8080 nu porneste"); return; }
    httpd_uri_t u[] = {
        { .uri = "/",                  .method = HTTP_GET, .handler = h_index },
        { .uri = "/index.html",        .method = HTTP_GET, .handler = h_index },
        { .uri = "/unit.html",         .method = HTTP_GET, .handler = h_index },
        { .uri = "/dashboard.html",    .method = HTTP_GET, .handler = h_index },
        { .uri = "/diag.html",         .method = HTTP_GET, .handler = h_diag },
        { .uri = "/api/status",        .method = HTTP_GET, .handler = h_status },
        { .uri = "/api/notifications", .method = HTTP_GET, .handler = h_notifications },
        { .uri = "/api/notifs",        .method = HTTP_GET, .handler = h_notifs },
        { .uri = "/api/notif",         .method = HTTP_GET, .handler = h_notif },
        { .uri = "/api/ack",           .method = HTTP_GET, .handler = h_ack },
        { .uri = "/api/pageinfo",      .method = HTTP_GET, .handler = h_pageinfo },
        { .uri = "/resources.json",    .method = HTTP_GET, .handler = h_res },
        { .uri = "/api/phone",         .method = HTTP_GET, .handler = h_phone },
        { .uri = "/2/core.js",         .method = HTTP_GET, .handler = h_js },
        { .uri = "/2/widgetengine/*",  .method = HTTP_GET, .handler = h_res },
        { .uri = "/api/*",             .method = HTTP_GET, .handler = h_empty },
        { .uri = "/*",                 .method = HTTP_GET, .handler = h_404 },     // orice altceva: logat + 404
    };
    for (size_t i = 0; i < sizeof u / sizeof u[0]; i++) httpd_register_uri_handler(srv, &u[i]);
    ESP_LOGI(TAG, "web pe 192.168.0.2:8080");
}

// ---------------- ecran Internet automat (ESP -> telnet unitate -> KIM tasta F) ----------------
static int unit_tcp_connect(int timeout_ms)
{
    int fd = socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) return -1;
    struct sockaddr_in a;
    memset(&a, 0, sizeof a);
    a.sin_family = AF_INET;
    a.sin_port = htons(23);
    a.sin_addr.s_addr = inet_addr("192.168.0.1");
    int flags = fcntl(fd, F_GETFL, 0);
    if (flags >= 0) fcntl(fd, F_SETFL, flags | O_NONBLOCK);
    int rc = connect(fd, (struct sockaddr *)&a, sizeof a);
    if (rc < 0 && errno != EINPROGRESS) { close(fd); return -1; }
    if (rc < 0) {
        fd_set wf; FD_ZERO(&wf); FD_SET(fd, &wf);
        struct timeval tv = { .tv_sec = timeout_ms / 1000, .tv_usec = (timeout_ms % 1000) * 1000 };
        int sr = select(fd + 1, NULL, &wf, NULL, &tv);
        if (sr <= 0) { close(fd); return -1; }
        int err = 0; socklen_t el = sizeof err;
        getsockopt(fd, SOL_SOCKET, SO_ERROR, &err, &el);
        if (err != 0) { close(fd); return -1; }
    }
    if (flags >= 0) fcntl(fd, F_SETFL, flags);
    return fd;
}

static bool unit_telnet_cmd(const char *cmd, char *out, size_t outsz, int read_ms)
{
    if (out && outsz) out[0] = 0;
    int fd = unit_tcp_connect(3000);
    if (fd < 0) return false;
    // ca Bridge /api/raw: nu trimitem negociere telnet; asteptam promptul initial ca shell-ul sa fie gata
    char pre[160];
    size_t prelen = 0;
    int64_t wait_prompt = esp_timer_get_time() + 900000;
    while (esp_timer_get_time() < wait_prompt) {
        fd_set rf; FD_ZERO(&rf); FD_SET(fd, &rf);
        struct timeval tv = { .tv_sec = 0, .tv_usec = 100000 };
        int sr = select(fd + 1, &rf, NULL, NULL, &tv);
        if (sr > 0 && FD_ISSET(fd, &rf)) {
            char b[96];
            int r = recv(fd, b, sizeof b, 0);
            if (r <= 0) break;
            size_t cp = (size_t)r;
            if (prelen + cp >= sizeof pre) cp = sizeof pre - 1 - prelen;
            if (cp > 0) { memcpy(pre + prelen, b, cp); prelen += cp; pre[prelen] = 0; }
            if (strstr(pre, "-> ")) break;
        }
    }
    char line[256];
    int ln = snprintf(line, sizeof line, "%s\r\n", cmd);
    if (ln > 0) send(fd, line, ln, 0);
    size_t o = 0;
    int64_t end = esp_timer_get_time() + (int64_t)read_ms * 1000;
    while (esp_timer_get_time() < end) {
        fd_set rf; FD_ZERO(&rf); FD_SET(fd, &rf);
        struct timeval tv = { .tv_sec = 0, .tv_usec = 100000 };
        int sr = select(fd + 1, &rf, NULL, NULL, &tv);
        if (sr > 0 && FD_ISSET(fd, &rf)) {
            char buf[192];
            int r = recv(fd, buf, sizeof buf, 0);
            if (r <= 0) break;
            if (out && outsz > 1) {
                size_t cp = (size_t)r;
                if (o + cp >= outsz) cp = outsz - 1 - o;
                if (cp > 0) { memcpy(out + o, buf, cp); o += cp; out[o] = 0; }
            }
        }
    }
    close(fd);
    return o > 0;
}

static bool src_pending(void) { return s_src_force || s_src_auto; }

static bool scr_delay(int ms)
{
    int steps = ms / 100;
    for (int i = 0; i < steps; i++) {
        if (s_scr_force || src_pending()) return false;
        vTaskDelay(pdMS_TO_TICKS(100));
    }
    return true;
}

static int parse_last_source(const char *out)
{
    if (!out) return -1;
    const char *p = strstr(out, "supervisor.Last_Source");
    if (!p) return -1;
    const char *c = strchr(p, ':');
    if (!c) return -1;
    return (int)strtol(c + 1, NULL, 10);
}

static uint32_t parse_mem_word_addr(const char *out, uint32_t addr, int idx);

static void source_bt_run(bool check_last)
{
    ESP_LOGI(TAG, "sursa BT: cerere %s", check_last ? "auto (verifica Last_Source)" : "manuala");
    diagf("src run %s eem=%d", check_last ? "auto" : "man", eem_mounted());
    char resp[384];
    if (check_last) {
        int last = -1;
        for (int t = 0; t < 8; t++) {
            if (!eem_mounted()) { vTaskDelay(pdMS_TO_TICKS(700)); t--; continue; }
            char cmd[192];
            snprintf(cmd, sizeof cmd,
                     "taskSpawn(\"tLS%u\",100,0,30000,0x01114ba4,\"up_common\",\"supervisor\",\"Last_Source\")",
                     (unsigned)(esp_timer_get_time() % 100000));
            if (unit_telnet_cmd(cmd, resp, sizeof resp, 3500)) {
                last = parse_last_source(resp);
                if (last >= 0) break;
            }
            ESP_LOGW(TAG, "sursa BT: Last_Source indisponibil (incercarea %d)", t + 1);
            vTaskDelay(pdMS_TO_TICKS(1500));
        }
        if (last < 0) { ESP_LOGW(TAG, "sursa BT: nu pot citi Last_Source, abandonez"); diagf("src last FAIL"); return; }
        ESP_LOGI(TAG, "sursa BT: Last_Source=%d", last);
        diagf("src last=%d", last);
        // comuta daca unitatea a pornit pe Radio (1) sau era deja pe Bluetooth (8);
        // pe alte surse (USB 9, JBX 5 etc.) nu interveni
        if (last != 8 && last != 1) { ESP_LOGI(TAG, "sursa BT: ultima sursa nu e Radio/BT (%d), nu comut", last); diagf("src skip last=%d", last); return; }
    }
    uint32_t inst = 0;
    for (int t = 0; t < 8 && !inst; t++) {
        if (!eem_mounted()) { vTaskDelay(pdMS_TO_TICKS(500)); continue; }
        if (unit_telnet_cmd("d 0x03677a10,1,4", resp, sizeof resp, 2000)) {
            inst = parse_mem_word_addr(resp, 0x03677a10u, 0);
            if (inst < 0x03000000u || inst >= 0x0f000000u) inst = 0;
        }
        if (!inst) {
            ESP_LOGW(TAG, "sursa BT: C_MGR_SRC invalid (incercarea %d)", t + 1);
            vTaskDelay(pdMS_TO_TICKS(1200));
        }
    }
    if (!inst) { ESP_LOGW(TAG, "sursa BT: nu am instanta C_MGR_SRC, abandonez"); diagf("src inst FAIL len=%u", (unsigned)strlen(resp)); diag_raw("src", resp); return; }
    diagf("src inst=0x%08x", (unsigned)inst);
    char cmd[176];
    snprintf(cmd, sizeof cmd,
             "taskSpawn(\"tSBT%u\",100,0,30000,0x01697958,0x%08x,0x1e600)",
             (unsigned)(esp_timer_get_time() % 100000), (unsigned)inst);
    ESP_LOGI(TAG, "sursa BT: trimit ActivateSourceID (inst=0x%08x)", (unsigned)inst);
    unit_telnet_cmd(cmd, resp, sizeof resp, 1500);
    uint32_t pos = 0;
    for (int k = 0; k < 4; k++) {
        vTaskDelay(pdMS_TO_TICKS(600));
        uint32_t addr = inst + 0xb4;
        uint32_t base = addr & ~0xFU;
        int idx = (int)((addr - base) / 4);
        char dcmd[48];
        snprintf(dcmd, sizeof dcmd, "d 0x%08x,4,4", (unsigned)base);
        if (unit_telnet_cmd(dcmd, resp, sizeof resp, 1600))
            pos = parse_mem_word_addr(resp, base, idx);
        if (pos == 8) break;
    }
    if (pos != 8) {
        snprintf(cmd, sizeof cmd,
                 "taskSpawn(\"tSF%u\",100,0,30000,0x016977d0,0x%08x,8,1,1)",
                 (unsigned)(esp_timer_get_time() % 100000), (unsigned)inst);
        ESP_LOGW(TAG, "sursa BT: fallback ForceSchedulerPosition");
        unit_telnet_cmd(cmd, resp, sizeof resp, 1500);
        vTaskDelay(pdMS_TO_TICKS(700));
        uint32_t addr = inst + 0xb4, base = addr & ~0xFU;
        int idx = (int)((addr - base) / 4);
        char dcmd[48];
        snprintf(dcmd, sizeof dcmd, "d 0x%08x,4,4", (unsigned)base);
        if (unit_telnet_cmd(dcmd, resp, sizeof resp, 1600))
            pos = parse_mem_word_addr(resp, base, idx);
    }
    ESP_LOGI(TAG, "sursa BT: SchedulPos=%u %s", (unsigned)pos, pos == 8 ? "Bluetooth OK" : "NU e 8");
    diagf("src pos=%u %s", (unsigned)pos, pos == 8 ? "OK" : "FAIL");
}

static uint32_t parse_mem_word_addr(const char *out, uint32_t addr, int idx)
{
    if (!out) return 0;
    for (const char *p = out; *p; p++) {
        if (*p != '0' || (p[1] != 'x' && p[1] != 'X')) continue;
        char *end = NULL;
        unsigned long v = strtoul(p + 2, &end, 16);
        if (!end || v != (unsigned long)addr) continue;
        // adresa trebuie urmata imediat de ':' (nu colon din linia NOTE:)
        const char *q = end;
        while (*q == ' ' || *q == '\t') q++;
        if (*q != ':') continue;
        q++;
        for (int i = 0; i <= idx; i++) {
            while (*q == ' ' || *q == '\t' || *q == '\r' || *q == '\n') q++;
            if (i == idx) return (uint32_t)strtoul(q, NULL, 16);
            while (*q && *q != ' ' && *q != '\t' && *q != '\r' && *q != '\n' && *q != '*') q++;
        }
    }
    return 0;
}

static void screen_auto_task(void *arg)
{
    (void)arg;
    bool done = false;
    int wait_cycles = 0;
    int64_t last_st = 0;
    while (1) {
        int64_t now_us = esp_timer_get_time();
        if (now_us - last_st > 10000000LL) {
            last_st = now_us;
            diagf("st fw=%d eem=%d usb=%d heap=%u scr=%d auto=%d",
                  SMEG_FW_VERSION, eem_mounted(), (int)tud_mounted(),
                  (unsigned)esp_get_free_heap_size(), eem_screen_state(), eem_auto_screen());
        }
        if (s_src_force || s_src_auto) {
            bool chk = s_src_auto ? true : false;
            s_src_force = 0; s_src_auto = 0;
            if (!eem_mounted()) {
                if (chk) s_src_auto = 1; else s_src_force = 1;
                vTaskDelay(pdMS_TO_TICKS(400));
                continue;
            }
            diagf("cmd %s eem=1", chk ? "asrc" : "src");
            source_bt_run(chk);
            continue;
        }
        bool force = false;
        if (s_scr_force) {
            if (!eem_mounted()) { vTaskDelay(pdMS_TO_TICKS(300)); continue; }
            s_scr_force = 0;
            force = true;
            diagf("cmd scr eem=1");
            done = false;
            wait_cycles = 0;
            s_scr_state = 1;
            ESP_LOGI(TAG, "ecran auto: TEST manual");
        }
        if (!eem_mounted()) { done = false; wait_cycles = 0; s_scr_state = 0; vTaskDelay(pdMS_TO_TICKS(500)); continue; }
        if (!s_auto_screen && !force) { done = false; wait_cycles = 0; vTaskDelay(pdMS_TO_TICKS(500)); continue; }
        if (done && !force) { vTaskDelay(pdMS_TO_TICKS(1000)); continue; }
        if (!force && wait_cycles < 16) { wait_cycles++; vTaskDelay(pdMS_TO_TICKS(500)); continue; }
        s_scr_state = 1;
        int64_t now = esp_timer_get_time();
        if (!force && s_last_http_us && (now - s_last_http_us) < 5000000LL) {
            ESP_LOGI(TAG, "ecran auto: pagina deja activa");
            s_scr_state = 4;
            done = true;
            wait_cycles = 0;
            continue;
        }
        bool ok = false;
        bool restart = false;
        int max_attempts = force ? 1 : 4;
        for (int attempt = 0; attempt < max_attempts && !ok && !restart; attempt++) {
            if (!s_auto_screen && !force) break;
            if (!eem_mounted()) break;
            char resp[288];
            uint32_t kim = 0;
            for (int t = 0; t < 5 && !kim; t++) {
                if (s_scr_force || src_pending()) { restart = true; break; }
                if (!unit_telnet_cmd("d 0x036774d0,1,4", resp, sizeof resp, 2200)) {
                    s_scr_state = 2;
                    ESP_LOGW(TAG, "ecran auto: telnet unit esuat (incercarea %d)", t + 1);
                    if (t == 0) diagf("scr telnet FAIL");
                    if (!scr_delay(1500)) { restart = true; break; }
                    continue;
                }
                kim = parse_mem_word_addr(resp, 0x036774d0u, 0);
                if (kim < 0x03000000u || kim >= 0x0f000000u) {
                    s_scr_state = 2;
                    ESP_LOGW(TAG, "ecran auto: KIM invalid raw=%.70s", resp);
                    if (t == 0) { diagf("scr kim INVALID len=%u", (unsigned)strlen(resp)); diag_raw("scr", resp); }
                    kim = 0;
                    if (!scr_delay(1500)) { restart = true; break; }
                }
            }
            if (restart) break;
            if (!kim) { if (!scr_delay(2500)) restart = true; continue; }
            s_scr_kim = kim;
            s_scr_tries++;
            char cmd[176];
            snprintf(cmd, sizeof cmd,
                     "taskSpawn(\"tKF%u\",100,0,30000,0x014da78c,0x%08x,0x64ca,0x46,0)",
                     (unsigned)(esp_timer_get_time() % 100000), (unsigned)kim);
            ESP_LOGI(TAG, "ecran auto: trimit F (KIM 0x%08x, incercarea %d%s)",
                     (unsigned)kim, attempt + 1, force ? " TEST" : "");
            s_scr_state = 3;
            diagf("scr F kim=0x%08x%s", (unsigned)kim, force ? " TEST" : "");
            uint32_t before_http = s_http;
            unit_telnet_cmd(cmd, resp, sizeof resp, 1600);
            int64_t wait_end = esp_timer_get_time() + 25000LL * 1000;
            while (esp_timer_get_time() < wait_end && (s_auto_screen || force)) {
                if (s_scr_force || src_pending()) { restart = true; break; }
                if (s_http != before_http) { ok = true; break; }
                vTaskDelay(pdMS_TO_TICKS(500));
            }
            if (restart) break;
            if (!ok) {
                s_scr_state = 5;
                ESP_LOGW(TAG, "ecran auto: fara HTTP dupa F (incercarea %d)", attempt + 1);
                diagf("scr nohttp try=%d", attempt + 1);
            }
        }
        if (ok) {
            s_scr_state = 4;
            ESP_LOGI(TAG, "ecran auto: Internet activ (HTTP de la unitate)");
            diagf("scr HTTP OK");
            done = true;
            wait_cycles = 0;
        } else if (!restart) {
            s_scr_state = 5;
            scr_delay(3000);
            wait_cycles = 0;
        }
    }
}

// stare periodica in loguri, ca sa apara si dupa ce inelul a sters mesajele de pornire
static void stat_cb(void *arg)
{
    (void)arg;
    ESP_LOGI(TAG, "stare: usb=%d eem=%d rx=%u txc=%u tx=%u drop=%u echo=%u http=%u", (int)tud_mounted(), (int)s_mounted,
             (unsigned)s_rx_frames, (unsigned)s_tx_calls, (unsigned)s_tx_frames, (unsigned)s_drop, (unsigned)s_echo, (unsigned)s_http);
    ble_srv_ensure_adv();
}

// ---------------- API public ----------------
void eem_start(void)
{
    static esp_netif_inherent_config_t base = ESP_NETIF_INHERENT_DEFAULT_ETH();
    static const uint8_t s_mac[6] = { 0x02, 0x24, 0x3a, 0x00, 0x00, 0x02 };
    base.flags = ESP_NETIF_FLAG_AUTOUP;
    base.ip_info = &s_ip;
    base.get_ip_event = 0;
    base.lost_ip_event = 0;
    base.if_key = "EEM_DEF";
    base.if_desc = "eem";
    base.route_prio = 10;
    memcpy(base.mac, s_mac, sizeof s_mac);
    esp_netif_config_t cfg = { .base = &base, .driver = NULL, .stack = ESP_NETIF_NETSTACK_DEFAULT_ETH };
    s_netif = esp_netif_new(&cfg);
    if (!s_netif) { ESP_LOGE(TAG, "esp_netif_new a esuat"); return; }
    s_drv.base.post_attach = post_attach;
    ESP_ERROR_CHECK(esp_netif_attach(s_netif, &s_drv));
    esp_netif_action_start(s_netif, 0, 0, 0);
    esp_err_t er = esp_netif_set_mac(s_netif, (uint8_t *)s_mac);
    if (er != ESP_OK) ESP_LOGE(TAG, "set_mac err %d", (int)er);
    esp_netif_action_connected(s_netif, 0, 0, 0);
    esp_netif_ip_info_t ipi;
    memset(&ipi, 0, sizeof ipi);
    esp_netif_get_ip_info(s_netif, &ipi);
    ESP_LOGI(TAG, "netif EEM ip=" IPSTR " mask=" IPSTR " gw=" IPSTR, IP2STR(&ipi.ip), IP2STR(&ipi.netmask), IP2STR(&ipi.gw));

    usb_test_load();
    usb_iad_load();
    tinyusb_config_t tusb_cfg = TINYUSB_DEFAULT_CONFIG();
    if (s_usb_iad) tusb_cfg.descriptor.device = s_usb_test ? &s_dev_desc_test_iad : &s_dev_desc_iad;
    else           tusb_cfg.descriptor.device = s_usb_test ? &s_dev_desc_test : &s_dev_desc;
    tusb_cfg.descriptor.string = s_usb_test ? s_strings_test : s_strings;
    tusb_cfg.descriptor.string_count = sizeof s_strings / sizeof s_strings[0];
    tusb_cfg.descriptor.full_speed_config = s_usb_iad ? s_cfg_desc_iad : s_cfg_desc;
    ESP_ERROR_CHECK(tinyusb_driver_install(&tusb_cfg));
    auto_screen_load();
    if (xTaskCreate(screen_auto_task, "scrauto", 4096, NULL, 3, NULL) != pdPASS)
        ESP_LOGE(TAG, "scrauto task fail");
    web_start();
    const esp_timer_create_args_t ta = { .callback = stat_cb, .name = "eemstat" };
    esp_timer_handle_t th;
    if (esp_timer_create(&ta, &th) == ESP_OK) esp_timer_start_periodic(th, 10 * 1000000ULL);
    ESP_LOGI(TAG, "EEM pornit: %s%s, IP 192.168.0.2/30", s_usb_test ? "TEST 1d6b:0104" : "243a:0001",
             s_usb_iad ? " + IAD 0xEF" : "");
}

int eem_mounted(void) { return s_mounted && tud_mounted(); }

void eem_stats(uint32_t *rx, uint32_t *tx, uint32_t *echo, uint32_t *http)
{
    if (rx) *rx = s_rx_frames;
    if (tx) *tx = s_tx_frames;
    if (echo) *echo = s_echo;
    if (http) *http = s_http;
}

void eem_status_line(char *out, size_t n)
{
    snprintf(out, n, "EEM %s r%u c%u t%u h%u", eem_mounted() ? "OK" : "wait",
             (unsigned)s_rx_frames, (unsigned)s_tx_calls, (unsigned)s_tx_frames, (unsigned)s_http);
}

void eem_msc_status_line(char *out, size_t n)
{
    snprintf(out, n, "MSC o%u r%u c%u SD%u e%d", s_msc_opened ? 1u : 0u,
             (unsigned)s_msc_raw, (unsigned)s_msc_cmds, s_sd_ok ? 1u : 0u, (int)s_sd_err);
}

void eem_diag_get(int *opened, unsigned *cmds, int *sd_ok, int *sd_err)
{
    if (opened) *opened = s_msc_opened ? 1 : 0;
    if (cmds) *cmds = (unsigned)s_msc_cmds;
    if (sd_ok) *sd_ok = s_sd_ok ? 1 : 0;
    if (sd_err) *sd_err = (int)s_sd_err;
}
