// SMEG USB modem emulator (ESP32-S3 / T-Dongle-S3)
// USB CDC-ACM + AT responder -> (next step) PPP server + WiFi NAT
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <ctype.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "freertos/queue.h"
#include "esp_log.h"
#include "esp_err.h"
#include "esp_timer.h"
#include "driver/gpio.h"
#include "driver/spi_master.h"
#include "esp_lcd_panel_io.h"
#include "tinyusb.h"
#include "tinyusb_default_config.h"
#include "tinyusb_cdc_acm.h"
#include "tusb.h"
#include "nvs_flash.h"
#include "nvs.h"
#include "esp_system.h"
#include "esp_wifi.h"
#include "esp_event.h"
#include "esp_netif.h"
#include "esp_heap_caps.h"
#include "ppp_srv.h"
#include "ota.h"
#include "fw_ver.h"
#include "wifi_cfg.h"
#include "ble_srv.h"
#include "modlog.h"
#include "unit_proxy.h"
#include "eem.h"
#include "ramwdt.h"

static const char *TAG = "smegmodem";

// Config descriptor standard CDC-ACM, dar cu bInterfaceProtocol = 1 (AT/V.250).
// TinyUSB pune protocol 0, iar driverul usb2CdcAcm din SMEG se inregistreaza pe (class=2, sub=2, proto=1).
static uint8_t s_cdc_cfg_desc[TUD_CONFIG_DESC_LEN + TUD_CDC_DESC_LEN] = {
    TUD_CONFIG_DESCRIPTOR(1, 2, 0, TUD_CONFIG_DESC_LEN + TUD_CDC_DESC_LEN,
                          TUSB_DESC_CONFIG_ATT_REMOTE_WAKEUP, 100),
    TUD_CDC_DESCRIPTOR(0, 4, 0x81, 8, 0x02, 0x82, 64),
};

// ---------------- LCD ST7735 80x160 (landscape 160x80) ----------------
#define LCD_HOST     SPI2_HOST
#define LCD_MOSI     3
#define LCD_SCLK     5
#define LCD_CS       4
#define LCD_DC       2
#define LCD_RST      1
#define LCD_BL       38
#define LCD_W        160
#define LCD_H        80

static esp_lcd_panel_io_handle_t lcd_io;
static uint16_t *fb;                 // LCD_W * LCD_H
static bool lcd_ready = false;
static int64_t screen_on_since = 0;
static volatile bool screen_on = true;
static bool display_off = false;

static bool display_off_load(void)
{
    uint8_t v = 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        nvs_get_u8(h, "disp_off", &v);
        nvs_close(h);
    }
    return v != 0;
}

static void display_off_save(bool off)
{
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_u8(h, "disp_off", off ? 1 : 0);
        nvs_commit(h);
        nvs_close(h);
    }
}

bool smeg_display_is_off(void) { return display_off; }

void smeg_display_set_off(bool off)
{
    display_off = off;
    display_off_save(off);
    if (off) {
        screen_on = false;
        if (lcd_ready) gpio_set_level(LCD_BL, 1);   // backlight OFF (activ-low)
    } else {
        screen_on_since = esp_timer_get_time();
        if (lcd_ready) {
            gpio_set_level(LCD_BL, 0);              // backlight ON
            screen_on = true;
        }
    }
}

static const uint8_t *glyph(char c)
{
    static const uint8_t g_space[5] = {0,0,0,0,0};
    static const uint8_t g_dash[5]  = {0x08,0x08,0x08,0x08,0x08};
    static const uint8_t g_dot[5]   = {0x00,0x60,0x60,0x00,0x00};
    static const uint8_t g_colon[5] = {0x00,0x36,0x36,0x00,0x00};
    static const uint8_t g_slash[5] = {0x20,0x10,0x08,0x04,0x02};
    static const uint8_t g_plus[5]  = {0x08,0x08,0x3E,0x08,0x08};
    static const uint8_t g_pct[5]   = {0x23,0x13,0x08,0x64,0x62};
    static const uint8_t g_eq[5]    = {0x14,0x14,0x14,0x14,0x14};
    static const uint8_t g_bang[5]  = {0x00,0x00,0x5F,0x00,0x00};
    static const uint8_t g_q[5]     = {0x02,0x01,0x51,0x09,0x06};
    static const uint8_t g_0[5] = {0x3E,0x51,0x49,0x45,0x3E};
    static const uint8_t g_1[5] = {0x00,0x42,0x7F,0x40,0x00};
    static const uint8_t g_2[5] = {0x42,0x61,0x51,0x49,0x46};
    static const uint8_t g_3[5] = {0x21,0x41,0x45,0x4B,0x31};
    static const uint8_t g_4[5] = {0x18,0x14,0x12,0x7F,0x10};
    static const uint8_t g_5[5] = {0x27,0x45,0x45,0x45,0x39};
    static const uint8_t g_6[5] = {0x3C,0x4A,0x49,0x49,0x30};
    static const uint8_t g_7[5] = {0x01,0x71,0x09,0x05,0x03};
    static const uint8_t g_8[5] = {0x36,0x49,0x49,0x49,0x36};
    static const uint8_t g_9[5] = {0x06,0x49,0x49,0x29,0x1E};
    static const uint8_t g_A[5] = {0x7E,0x11,0x11,0x11,0x7E};
    static const uint8_t g_B[5] = {0x7F,0x49,0x49,0x49,0x36};
    static const uint8_t g_C[5] = {0x3E,0x41,0x41,0x41,0x22};
    static const uint8_t g_D[5] = {0x7F,0x41,0x41,0x22,0x1C};
    static const uint8_t g_E[5] = {0x7F,0x49,0x49,0x49,0x41};
    static const uint8_t g_F[5] = {0x7F,0x09,0x09,0x09,0x01};
    static const uint8_t g_G[5] = {0x3E,0x41,0x49,0x49,0x7A};
    static const uint8_t g_H[5] = {0x7F,0x08,0x08,0x08,0x7F};
    static const uint8_t g_I[5] = {0x00,0x41,0x7F,0x41,0x00};
    static const uint8_t g_J[5] = {0x20,0x40,0x41,0x3F,0x01};
    static const uint8_t g_K[5] = {0x7F,0x08,0x14,0x22,0x41};
    static const uint8_t g_L[5] = {0x7F,0x40,0x40,0x40,0x40};
    static const uint8_t g_M[5] = {0x7F,0x02,0x0C,0x02,0x7F};
    static const uint8_t g_N[5] = {0x7F,0x04,0x08,0x10,0x7F};
    static const uint8_t g_O[5] = {0x3E,0x41,0x41,0x41,0x3E};
    static const uint8_t g_P[5] = {0x7F,0x09,0x09,0x09,0x06};
    static const uint8_t g_Q[5] = {0x3E,0x41,0x51,0x21,0x5E};
    static const uint8_t g_R[5] = {0x7F,0x09,0x19,0x29,0x46};
    static const uint8_t g_S[5] = {0x46,0x49,0x49,0x49,0x31};
    static const uint8_t g_T[5] = {0x01,0x01,0x7F,0x01,0x01};
    static const uint8_t g_U[5] = {0x3F,0x40,0x40,0x40,0x3F};
    static const uint8_t g_V[5] = {0x1F,0x20,0x40,0x20,0x1F};
    static const uint8_t g_W[5] = {0x3F,0x40,0x38,0x40,0x3F};
    static const uint8_t g_X[5] = {0x63,0x14,0x08,0x14,0x63};
    static const uint8_t g_Y[5] = {0x07,0x08,0x70,0x08,0x07};
    static const uint8_t g_Z[5] = {0x61,0x51,0x49,0x45,0x43};
    c = (char)toupper((unsigned char)c);
    switch (c) {
    case ' ': return g_space;
    case '-': return g_dash;
    case '.': return g_dot;
    case ':': return g_colon;
    case '/': return g_slash;
    case '+': return g_plus;
    case '%': return g_pct;
    case '=': return g_eq;
    case '!': return g_bang;
    case '?': return g_q;
    case '0': return g_0; case '1': return g_1; case '2': return g_2; case '3': return g_3;
    case '4': return g_4; case '5': return g_5; case '6': return g_6; case '7': return g_7;
    case '8': return g_8; case '9': return g_9;
    case 'A': return g_A; case 'B': return g_B; case 'C': return g_C; case 'D': return g_D;
    case 'E': return g_E; case 'F': return g_F; case 'G': return g_G; case 'H': return g_H;
    case 'I': return g_I; case 'J': return g_J; case 'K': return g_K; case 'L': return g_L;
    case 'M': return g_M; case 'N': return g_N; case 'O': return g_O; case 'P': return g_P;
    case 'Q': return g_Q; case 'R': return g_R; case 'S': return g_S; case 'T': return g_T;
    case 'U': return g_U; case 'V': return g_V; case 'W': return g_W; case 'X': return g_X;
    case 'Y': return g_Y; case 'Z': return g_Z;
    default: return g_space;
    }
}

static void lcd_cmd(uint8_t cmd, const uint8_t *data, size_t len)
{
    if (!lcd_io) return;
    esp_lcd_panel_io_tx_param(lcd_io, cmd, data, len);
}

static void lcd_init(void)
{
    gpio_config_t io_conf = {
        .pin_bit_mask = (1ULL << LCD_BL) | (1ULL << LCD_RST),
        .mode = GPIO_MODE_OUTPUT,
    };
    gpio_config(&io_conf);
    // Backlight e ACTIV-LOW pe T-Dongle-S3 (0 = aprins, 1 = stins)
    gpio_set_level(LCD_BL, 1);
    gpio_set_level(LCD_RST, 1);
    vTaskDelay(pdMS_TO_TICKS(20));
    gpio_set_level(LCD_RST, 0);
    vTaskDelay(pdMS_TO_TICKS(20));
    gpio_set_level(LCD_RST, 1);
    vTaskDelay(pdMS_TO_TICKS(120));

    spi_bus_config_t buscfg = {
        .mosi_io_num = LCD_MOSI,
        .miso_io_num = -1,
        .sclk_io_num = LCD_SCLK,
        .quadwp_io_num = -1,
        .quadhd_io_num = -1,
        .max_transfer_sz = LCD_W * LCD_H * 2 + 16,
    };
    if (spi_bus_initialize(LCD_HOST, &buscfg, SPI_DMA_CH_AUTO) != ESP_OK) {
        ESP_LOGW(TAG, "spi bus init fail");
        return;
    }
    esp_lcd_panel_io_spi_config_t io_config = {
        .dc_gpio_num = LCD_DC,
        .cs_gpio_num = LCD_CS,
        .pclk_hz = 20 * 1000 * 1000,
        .lcd_cmd_bits = 8,
        .lcd_param_bits = 8,
        .spi_mode = 0,
        .trans_queue_depth = 10,
    };
    if (esp_lcd_new_panel_io_spi((esp_lcd_spi_bus_handle_t)LCD_HOST, &io_config, &lcd_io) != ESP_OK) {
        ESP_LOGW(TAG, "lcd io fail");
        return;
    }

    // Secventa oficiala LilyGO T-Dongle-S3 (esp_lcd_st7735)
    lcd_cmd(0x11, NULL, 0); vTaskDelay(pdMS_TO_TICKS(100));       // SLPOUT
    static const uint8_t madctl_bgr[] = {0x08};                   // BGR
    static const uint8_t colmod[] = {0x05};                       // 16 bit
    lcd_cmd(0x36, madctl_bgr, 1);
    lcd_cmd(0x3A, colmod, 1);

    lcd_cmd(0x01, NULL, 0); vTaskDelay(pdMS_TO_TICKS(150));       // SWRESET
    lcd_cmd(0x11, NULL, 0); vTaskDelay(pdMS_TO_TICKS(120));       // SLPOUT
    static const uint8_t frm1[] = {0x05, 0x3A, 0x3A};
    static const uint8_t frm3[] = {0x05, 0x3A, 0x3A, 0x05, 0x3A, 0x3A};
    static const uint8_t invc[] = {0x03};
    static const uint8_t pw1[]  = {0x62, 0x02, 0x04};
    static const uint8_t pw2[]  = {0xC0};
    static const uint8_t pw3[]  = {0x0D, 0x00};
    static const uint8_t pw4[]  = {0x8D, 0x6A};
    static const uint8_t pw5[]  = {0x8D, 0xEE};
    static const uint8_t vm1[]  = {0x0E};
    static const uint8_t gm1[]  = {0x10,0x0E,0x02,0x03,0x0E,0x07,0x02,0x07,0x0A,0x12,0x27,0x37,0x00,0x0D,0x0E,0x10};
    static const uint8_t gm2[]  = {0x10,0x0E,0x03,0x03,0x0F,0x06,0x02,0x08,0x0A,0x13,0x26,0x36,0x00,0x0D,0x0E,0x10};
    static const uint8_t madctl[] = {0xA8};                       // landscape: MY|MV|BGR

    lcd_cmd(0xB1, frm1, sizeof frm1);
    lcd_cmd(0xB2, frm1, sizeof frm1);
    lcd_cmd(0xB3, frm3, sizeof frm3);
    lcd_cmd(0xB4, invc, sizeof invc);
    lcd_cmd(0xC0, pw1, sizeof pw1);
    lcd_cmd(0xC1, pw2, sizeof pw2);
    lcd_cmd(0xC2, pw3, sizeof pw3);
    lcd_cmd(0xC3, pw4, sizeof pw4);
    lcd_cmd(0xC4, pw5, sizeof pw5);
    lcd_cmd(0xC5, vm1, sizeof vm1);
    lcd_cmd(0x21, NULL, 0);                                       // INVON
    lcd_cmd(0x3A, colmod, sizeof colmod);
    lcd_cmd(0xE0, gm1, sizeof gm1);
    lcd_cmd(0xE1, gm2, sizeof gm2);
    lcd_cmd(0x13, NULL, 0);                                       // NORON
    vTaskDelay(pdMS_TO_TICKS(10));
    lcd_cmd(0x29, NULL, 0);                                       // DISPON
    lcd_cmd(0x36, madctl, sizeof madctl);                         // landscape
    lcd_cmd(0x29, NULL, 0);                                       // DISPON

    lcd_ready = true;
    display_off = display_off_load();
    screen_on_since = esp_timer_get_time();
    if (display_off) {
        screen_on = false;
        gpio_set_level(LCD_BL, 1);  // ramane stins
    } else {
        screen_on = true;
        gpio_set_level(LCD_BL, 0);  // aprinde backlight
    }
    // framebuffer-ul (25.6 KB DMA) NU se aloca aici: doar cat ecranul e aprins, in screen_task
    ESP_LOGI(TAG, "lcd ok%s heap=%u", display_off ? " (OFF)" : "", (unsigned)esp_get_free_heap_size());
}

// framebuffer LCD (160x80x2 = 25.6 KB DMA): alocat doar cat ecranul e aprins, eliberat la stingere.
// FARA ESP_LOGI aici: se cheama din screen_task (stiva mica) si logarea acolo dadea stack overflow la boot.
static bool lcd_fb_alloc(void)
{
    if (fb) return true;
    fb = heap_caps_malloc(LCD_W * LCD_H * 2, MALLOC_CAP_DMA);
    if (!fb) return false;
    memset(fb, 0, LCD_W * LCD_H * 2);
    return true;
}

static void lcd_fb_free(void)
{
    if (!fb) return;
    heap_caps_free(fb);
    fb = NULL;
}

static void lcd_flush(void)
{
    if (!lcd_ready || !fb) return;
    // 16 bit big-endian
    uint8_t *raw = (uint8_t *)fb;
    for (int i = 0; i < LCD_W * LCD_H; i++) {
        uint8_t t = raw[2 * i]; raw[2 * i] = raw[2 * i + 1]; raw[2 * i + 1] = t;
    }
    uint16_t x0 = 1, x1 = LCD_W, y0 = 26, y1 = 26 + LCD_H - 1;
    uint8_t c[4];
    c[0] = x0 >> 8; c[1] = x0 & 0xFF; c[2] = x1 >> 8; c[3] = x1 & 0xFF;
    lcd_cmd(0x2A, c, 4);
    c[0] = y0 >> 8; c[1] = y0 & 0xFF; c[2] = y1 >> 8; c[3] = y1 & 0xFF;
    lcd_cmd(0x2B, c, 4);
    esp_lcd_panel_io_tx_color(lcd_io, 0x2C, (const uint8_t *)fb, LCD_W * LCD_H * 2);
}

static void lcd_clear(uint16_t color)
{
    if (!fb) return;
    for (int i = 0; i < LCD_W * LCD_H; i++) fb[i] = color;
}

static void lcd_char(int x, int y, char ch, uint16_t color, int scale)
{
    if (!fb) return;
    const uint8_t *g = glyph(ch);
    for (int col = 0; col < 5; col++) {
        uint8_t bits = g[col];
        for (int row = 0; row < 7; row++) {
            if (bits & (1 << row)) {
                for (int sx = 0; sx < scale; sx++)
                    for (int sy = 0; sy < scale; sy++) {
                        int px = x + col * scale + sx;
                        int py = y + row * scale + sy;
                        if (px >= 0 && px < LCD_W && py >= 0 && py < LCD_H)
                            fb[py * LCD_W + px] = color;
                    }
            }
        }
    }
}

static void lcd_text(int x, int y, const char *s, uint16_t color)
{
    for (; *s; s++, x += 6)
        lcd_char(x, y, *s, color, 1);
}

// ---------------- diagnostic reset/crash ----------------
static const char *s_rst_name = "UNKNOWN";
static char s_prev_crumb[12] = "-";
static char s_last_crumb[12] = "-";
static int64_t s_crumb_nvs_us = 0;

static const char *rst_short(esp_reset_reason_t r)
{
    switch (r) {
    case ESP_RST_POWERON:   return "PWRON";
    case ESP_RST_SW:        return "SW";
    case ESP_RST_PANIC:     return "PANIC";
    case ESP_RST_INT_WDT:   return "INTWDT";
    case ESP_RST_TASK_WDT:  return "TSKWDT";
    case ESP_RST_WDT:       return "WDT";
    case ESP_RST_BROWNOUT:  return "BROWN";
    case ESP_RST_DEEPSLEEP: return "SLP";
    case ESP_RST_EXT:       return "EXT";
    default:                return "UNKNOWN";
    }
}

void smeg_diag_init(void)
{
    s_rst_name = rst_short(esp_reset_reason());
    s_prev_crumb[0] = '-'; s_prev_crumb[1] = 0;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        size_t len = sizeof s_prev_crumb;
        if (nvs_get_str(h, "crumb", s_prev_crumb, &len) != ESP_OK ||
            !s_prev_crumb[0]) {
            s_prev_crumb[0] = '-'; s_prev_crumb[1] = 0;
        }
        nvs_close(h);
    }
    strncpy(s_last_crumb, "boot", sizeof s_last_crumb - 1);
    s_last_crumb[sizeof s_last_crumb - 1] = 0;
    nvs_handle_t w;
    if (nvs_open("smegcfg", NVS_READWRITE, &w) == ESP_OK) {
        nvs_set_str(w, "crumb", "boot");
        nvs_commit(w);
        nvs_close(w);
    }
    s_crumb_nvs_us = esp_timer_get_time();
}

const char *smeg_reset_str(void) { return s_rst_name; }
const char *smeg_prev_crumb(void) { return s_prev_crumb; }

void smeg_crumb(const char *s)
{
    if (!s || !s[0]) return;
    char b[12];
    size_t n = strlen(s);
    if (n > 8) n = 8;
    memcpy(b, s, n);
    b[n] = 0;
    if (strcmp(b, s_last_crumb) == 0) return;
    strncpy(s_last_crumb, b, sizeof s_last_crumb - 1);
    s_last_crumb[sizeof s_last_crumb - 1] = 0;
    int64_t now = esp_timer_get_time();
    if (now - s_crumb_nvs_us < 3000000LL) return;    // limiteaza scrierile in NVS
    s_crumb_nvs_us = now;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_str(h, "crumb", b);
        nvs_commit(h);
        nvs_close(h);
    }
}

// ---------------- status for display ----------------
static volatile int usb_connected = 0;
int smeg_usb_connected(void) { return usb_connected || tud_mounted(); }
static volatile int at_count = 0;
static char last_at[24] = "-";
static volatile int ppp_state = 0;      // 0 off, 1 ready/connect
static char wifi_line[24] = "WIFI OFF";
static char ip_line[24] = "-";
static volatile int wifi_state = 0;     // 0 off, 1 connecting, 2 got ip, 3 fail
static volatile int s_wifi_on = 1;
static QueueHandle_t s_wifi_q;
static bool s_has_creds = false;
void smeg_screen_wake(void);

static bool wifi_state_load(void)
{
    uint8_t v = 1;
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READONLY, &h) == ESP_OK) {
        nvs_get_u8(h, "wifi_on", &v);
        nvs_close(h);
    }
    return v != 0;
}

static void wifi_state_save(int on)
{
    nvs_handle_t h;
    if (nvs_open("smegcfg", NVS_READWRITE, &h) == ESP_OK) {
        nvs_set_u8(h, "wifi_on", on ? 1 : 0);
        nvs_commit(h);
        nvs_close(h);
    }
}

void smeg_wifi_request(int on)
{
    int v = on ? 1 : 0;
    if (s_wifi_q) xQueueSend(s_wifi_q, &v, 0);
}

int smeg_wifi_is_on(void) { return s_wifi_on; }

static void wifi_ctl_task(void *arg)
{
    (void)arg;
    int on;
    while (xQueueReceive(s_wifi_q, &on, portMAX_DELAY) == pdTRUE) {
        on = on ? 1 : 0;
        if (on == s_wifi_on) continue;
        if (on) {
            esp_err_t e = esp_wifi_start();
            ESP_LOGI(TAG, "WiFi BLE ON: %d", (int)e);
            if (e == ESP_OK) {
                esp_wifi_set_max_tx_power(40);
                s_wifi_on = 1;
                wifi_state = s_has_creds ? 1 : 0;
                if (!s_has_creds) {
                    strcpy(wifi_line, "AP " SMEG_AP_SSID);
                    strcpy(ip_line, "192.168.4.1");
                }
                wifi_state_save(1);
            }
        } else {
            esp_err_t e = esp_wifi_stop();
            ESP_LOGI(TAG, "WiFi BLE OFF: %d", (int)e);
            if (e == ESP_OK) {
                s_wifi_on = 0;
                wifi_state = 0;
                strcpy(wifi_line, "WIFI OFF");
                ip_line[0] = 0;
                wifi_state_save(0);
            }
        }
        smeg_screen_wake();
    }
}

void smeg_screen_wake(void)
{
    if (display_off) return;
    screen_on_since = esp_timer_get_time();
    if (!screen_on && lcd_ready) {
        gpio_set_level(LCD_BL, 0);      // backlight ON (activ-low)
        screen_on = true;
    }
}

// stingere fortata (RAM watchdog): screen_task elibereaza framebuffer-ul la urmatorul tick
void smeg_screen_force_off(void)
{
    if (!lcd_ready) return;
    screen_on = false;
    gpio_set_level(LCD_BL, 1);          // backlight OFF (activ-low)
}

void smeg_screen_compose(char *title, size_t tsz, char lines[6][96])
{
    snprintf(title, tsz, "SMEG USB3G%s%s", eem_usb_test_mode() ? " TEST" : "",
             eem_usb_iad_mode() ? " IAD" : "");
#if SMEG_USB_EEM
    snprintf(lines[0], 96, "USB: %s", smeg_usb_connected() ? "MOUNT" : "WAIT");
    eem_status_line(lines[1], 96);
    eem_msc_status_line(lines[2], 96);
#else
    snprintf(lines[0], 96, "USB: %s", smeg_usb_connected() ? "CDC OK" : "WAIT");
    snprintf(lines[1], 96, "AT:%d %s", at_count, last_at);
    snprintf(lines[2], 96, "PPP: %s", (ppp_state && ppp_srv_running()) ? "RUNNING" : (ppp_state ? "START.." : "OFF"));
#endif
    snprintf(lines[3], 96, "%s %s", wifi_line, ip_line);
    ota_get_status(lines[4], 96);
    snprintf(lines[5], 96, "v%s R:%s %s", SMEG_FW_VERSION_STR, smeg_reset_str(), smeg_prev_crumb());
}

static void screen_task(void *arg)
{
    char title[48], ls[6][96];
    while (1) {
        if (display_off) {
            if (screen_on) {
                gpio_set_level(LCD_BL, 1);      // backlight OFF (activ-low)
                screen_on = false;
            }
            lcd_fb_free();
            vTaskDelay(pdMS_TO_TICKS(500));
            continue;
        }
        int64_t idle_ms = (esp_timer_get_time() - screen_on_since) / 1000;
        if (screen_on && idle_ms > (int64_t)wifi_cfg_screen_timeout() * 1000) {
            gpio_set_level(LCD_BL, 1);      // backlight OFF (activ-low)
            screen_on = false;
        }
        if (!screen_on) lcd_fb_free();
        if (screen_on && lcd_ready && !fb && !lcd_fb_alloc()) {
            vTaskDelay(pdMS_TO_TICKS(500));
            continue;
        }
        if (screen_on && lcd_ready) {
            lcd_clear(0x0000);
            smeg_screen_compose(title, sizeof title, ls);
            lcd_text(2, 2, title, 0x07E0);
            lcd_text(2, 12, ls[0], 0xFFFF);
            lcd_text(2, 22, ls[1], 0xFFFF);
            lcd_text(2, 32, ls[2], 0xFFFF);
            lcd_text(2, 42, ls[3], 0x07FF);
            lcd_text(2, 53, ls[4], 0xFFE0);
            lcd_text(2, 68, ls[5], 0x8410);
            lcd_flush();
        }
        vTaskDelay(pdMS_TO_TICKS(500));
    }
}

// ---------------- USB CDC-ACM + AT ----------------
#define RX_BUF_SIZE CONFIG_TINYUSB_CDC_RX_BUFSIZE + 1
typedef struct {
    uint8_t buf[RX_BUF_SIZE];
    size_t len;
    uint8_t itf;
} cdc_msg_t;

static QueueHandle_t cdc_q;

static void cdc_rx_cb(int itf, cdcacm_event_t *event)
{
    uint8_t tmp[RX_BUF_SIZE];
    size_t n = 0;
    if (tinyusb_cdcacm_read(itf, tmp, CONFIG_TINYUSB_CDC_RX_BUFSIZE, &n) == ESP_OK && n > 0) {
        cdc_msg_t m;
        memcpy(m.buf, tmp, n);
        m.len = n;
        m.itf = (uint8_t)itf;
        xQueueSend(cdc_q, &m, 0);
    }
}

static void cdc_line_cb(int itf, cdcacm_event_t *event)
{
    usb_connected = event->line_state_changed_data.dtr ? 1 : 0;
}

static void cdc_send(const char *s)
{
    tinyusb_cdcacm_write_queue(TINYUSB_CDC_ACM_0, (const uint8_t *)s, strlen(s));
    tinyusb_cdcacm_write_flush(TINYUSB_CDC_ACM_0, 0);
}

static int echo_on = 1;
static char line_buf[256];
static int line_len = 0;
static volatile int in_ppp = 0;

static void at_handle(char *line)
{
    // trim
    while (*line == ' ' || *line == '\t') line++;
    int n = (int)strlen(line);
    while (n > 0 && (line[n - 1] == '\r' || line[n - 1] == '\n' || line[n - 1] == ' ')) line[--n] = 0;
    if (n == 0) return;

    at_count++;
    strncpy(last_at, line, sizeof(last_at) - 1);
    last_at[sizeof(last_at) - 1] = 0;
    smeg_screen_wake();
    ESP_LOGI(TAG, "AT: %s", line);

    if (strcmp(line, "AT") == 0) { cdc_send("\r\nOK\r\n"); return; }
    if (strcmp(line, "ATE0") == 0) { echo_on = 0; cdc_send("\r\nOK\r\n"); return; }
    if (strcmp(line, "ATE1") == 0) { echo_on = 1; cdc_send("\r\nOK\r\n"); return; }
    if (strcmp(line, "ATI") == 0) {
        cdc_send("\r\nManufacturer: HUAWEI\r\nModel: E173\r\nRevision: " SMEG_FW_VERSION_STR
                 "\r\nIMEI: 352099001761481\r\n+GCAP: +CGSM,+DS,+ES\r\n\r\nOK\r\n");
        return;
    }
    if (strcmp(line, "AT+CGMI") == 0 || strcmp(line, "AT+GMI") == 0) {
        cdc_send("\r\nHUAWEI\r\nOK\r\n"); return;
    }
    if (strcmp(line, "AT+CGMM") == 0 || strcmp(line, "AT+GMM") == 0) {
        cdc_send("\r\nE173\r\nOK\r\n"); return;
    }
    if (strcmp(line, "AT+CGMR") == 0 || strcmp(line, "AT+GMR") == 0) {
        cdc_send("\r\n" SMEG_FW_VERSION_STR "\r\nOK\r\n"); return;
    }
    if (strcmp(line, "AT+CGSN") == 0 || strcmp(line, "AT+GSN") == 0) {
        cdc_send("\r\n352099001761481\r\nOK\r\n"); return;
    }
    if (strncmp(line, "AT+SMEGWIFI?", 12) == 0) {
        char ws[40] = {0}, wp[72] = {0}, resp[140];
        if (wifi_cfg_load(ws, sizeof ws, wp, sizeof wp)) {
            snprintf(resp, sizeof resp, "\r\n+SMEGWIFI: \"%s\"\r\nOK\r\n", ws);
        } else {
            snprintf(resp, sizeof resp, "\r\n+SMEGWIFI: none\r\nOK\r\n");
        }
        cdc_send(resp);
        return;
    }
    if (strncmp(line, "AT+SMEGWIFI=", 12) == 0) {
        char arg[160];
        strncpy(arg, line + 12, sizeof(arg) - 1);
        arg[sizeof(arg) - 1] = 0;
        char *s1 = arg, *s2 = NULL;
        if (*s1 == '"') {
            s1++;
            char *q = strchr(s1, '"');
            if (q) { *q = 0; s2 = q + 1; if (*s2 == ',') s2++; if (*s2 == '"') s2++; char *q2 = strrchr(s2, '"'); if (q2) *q2 = 0; }
        } else {
            char *cm = strchr(s1, ',');
            if (cm) { *cm = 0; s2 = cm + 1; }
        }
        if (!s2) s2 = "";
        if (wifi_cfg_save(s1, s2)) {
            cdc_send("\r\nOK\r\n");
            wifi_cfg_reboot_later();
        } else {
            cdc_send("\r\nERROR\r\n");
        }
        return;
    }
    if (strncmp(line, "AT+SMEGWIFIRESET", 16) == 0 || strncmp(line, "AT+SMEGRESET", 12) == 0) {
        wifi_cfg_clear();
        cdc_send("\r\nOK\r\n");
        wifi_cfg_reboot_later();
        return;
    }
    if (strcmp(line, "AT+CSQ") == 0) { cdc_send("\r\n+CSQ: 20,99\r\n\r\nOK\r\n"); return; }
    if (strcmp(line, "AT+CREG?") == 0) { cdc_send("\r\n+CREG: 0,1\r\n\r\nOK\r\n"); return; }
    if (strcmp(line, "AT+CGREG?") == 0) { cdc_send("\r\n+CGREG: 0,1\r\n\r\nOK\r\n"); return; }
    if (strcmp(line, "AT+COPS?") == 0) { cdc_send("\r\n+COPS: 0,0,\"SMEG\"\r\n\r\nOK\r\n"); return; }
    if (strcmp(line, "AT+CPIN?") == 0) { cdc_send("\r\n+CPIN: READY\r\n\r\nOK\r\n"); return; }
    if (strcmp(line, "AT+CFUN?") == 0) { cdc_send("\r\n+CFUN: 1\r\n\r\nOK\r\n"); return; }
    if (strncmp(line, "AT+CGDCONT", 10) == 0) { cdc_send("\r\nOK\r\n"); return; }
    if (strncmp(line, "AT+CGACT", 8) == 0) { cdc_send("\r\nOK\r\n"); return; }
    if (strncmp(line, "AT+CFUN=", 8) == 0) { cdc_send("\r\nOK\r\n"); return; }
    if (strncmp(line, "AT+CEREG", 8) == 0) { cdc_send("\r\n+CEREG: 0,1\r\n\r\nOK\r\n"); return; }
    if (strncmp(line, "AT+CGATT", 8) == 0) { cdc_send("\r\n+CGATT: 1\r\n\r\nOK\r\n"); return; }
    if (strncmp(line, "AT&F", 4) == 0 || strncmp(line, "ATZ", 3) == 0) { cdc_send("\r\nOK\r\n"); return; }
    if (strncmp(line, "ATD*99", 6) == 0) {
        cdc_send("\r\nCONNECT\r\n");
        in_ppp = 1;
        ppp_state = 1;
        ppp_srv_start();
        smeg_screen_wake();
        ESP_LOGI(TAG, "PPP requested");
        return;
    }
    if (strcmp(line, "ATH") == 0 || strcmp(line, "ATH0") == 0) {
        in_ppp = 0; ppp_state = 0; cdc_send("\r\nOK\r\n"); return;
    }
    if (strncmp(line, "AT", 2) == 0) { cdc_send("\r\nOK\r\n"); return; }
    cdc_send("\r\nERROR\r\n");
}

static void cdc_task(void *arg)
{
    cdc_msg_t m;
    while (1) {
        if (xQueueReceive(cdc_q, &m, portMAX_DELAY)) {
            usb_connected = 1;
            smeg_screen_wake();
            if (in_ppp) {
                ppp_srv_input(m.buf, m.len);
                continue;
            }
            for (size_t i = 0; i < m.len; i++) {
                char ch = (char)m.buf[i];
                if (echo_on) tinyusb_cdcacm_write_queue(TINYUSB_CDC_ACM_0, (const uint8_t *)&ch, 1);
                if (ch == '\r' || ch == '\n') {
                    if (line_len > 0) {
                        line_buf[line_len] = 0;
                        at_handle(line_buf);
                        line_len = 0;
                    }
                } else if (line_len < (int)sizeof(line_buf) - 1) {
                    line_buf[line_len++] = ch;
                }
            }
            tinyusb_cdcacm_write_flush(TINYUSB_CDC_ACM_0, 0);
        }
    }
}

// ---------------- WiFi STA (pentru NAT, mai tarziu) ----------------
static void wifi_event(void *arg, esp_event_base_t base, int32_t id, void *data)
{
    if (base == WIFI_EVENT && id == WIFI_EVENT_STA_START) {
        if (s_has_creds) esp_wifi_connect();
    } else if (base == WIFI_EVENT && id == WIFI_EVENT_STA_DISCONNECTED) {
        if (s_has_creds) {
            wifi_state = 3;
            strcpy(wifi_line, "WIFI RETRY");
            esp_wifi_connect();
        }
    } else if (base == IP_EVENT && id == IP_EVENT_STA_GOT_IP) {
        ip_event_got_ip_t *ev = (ip_event_got_ip_t *)data;
        wifi_state = 2;
        strcpy(wifi_line, "WIFI OK");
        snprintf(ip_line, sizeof ip_line, IPSTR, IP2STR(&ev->ip_info.ip));
        char gw[24];
        snprintf(gw, sizeof gw, IPSTR, IP2STR(&ev->ip_info.gw));
        ota_set_gateway(gw);
        ESP_LOGI(TAG, "wifi ip " IPSTR " gw %s", IP2STR(&ev->ip_info.ip), gw);
    } else if (base == WIFI_EVENT && id == WIFI_EVENT_AP_START) {
        smeg_crumb("ap_start");
        ESP_LOGI(TAG, "AP start");
    } else if (base == WIFI_EVENT && id == WIFI_EVENT_AP_STOP) {
        smeg_crumb("ap_stop");
        ESP_LOGI(TAG, "AP stop");
    } else if (base == WIFI_EVENT && id == WIFI_EVENT_AP_STACONNECTED) {
        wifi_event_ap_staconnected_t *ev = (wifi_event_ap_staconnected_t *)data;
        smeg_crumb("ap_conn");
        ESP_LOGI(TAG, "AP STA connect aid=%u heap=%u", (unsigned)ev->aid, (unsigned)esp_get_free_heap_size());
        smeg_screen_wake();
    } else if (base == WIFI_EVENT && id == WIFI_EVENT_AP_STADISCONNECTED) {
        wifi_event_ap_stadisconnected_t *ev = (wifi_event_ap_stadisconnected_t *)data;
        smeg_crumb("ap_disc");
        ESP_LOGI(TAG, "AP STA disconnect aid=%u heap=%u", (unsigned)ev->aid, (unsigned)esp_get_free_heap_size());
    }
}

static void wifi_start(void)
{
    char ssid[33] = {0}, pass[65] = {0};
    s_has_creds = wifi_cfg_load(ssid, sizeof ssid, pass, sizeof pass);
    if (!s_has_creds && strlen(CONFIG_SMEG_WIFI_SSID) > 0) {
        strncpy(ssid, CONFIG_SMEG_WIFI_SSID, sizeof ssid - 1);
        strncpy(pass, CONFIG_SMEG_WIFI_PASS, sizeof pass - 1);
        s_has_creds = true;
    }

    esp_netif_t *sta = esp_netif_create_default_wifi_sta();
    ppp_srv_set_sta_netif(sta);
    esp_netif_create_default_wifi_ap();

    wifi_init_config_t cfg = WIFI_INIT_CONFIG_DEFAULT();
    esp_wifi_init(&cfg);
    esp_event_handler_instance_register(WIFI_EVENT, ESP_EVENT_ANY_ID, &wifi_event, NULL, NULL);
    esp_event_handler_instance_register(IP_EVENT, IP_EVENT_STA_GOT_IP, &wifi_event, NULL, NULL);

    wifi_config_t apc = {0};
    strncpy((char *)apc.ap.ssid, SMEG_AP_SSID, sizeof apc.ap.ssid - 1);
    strncpy((char *)apc.ap.password, SMEG_AP_PASS, sizeof apc.ap.password - 1);
    apc.ap.ssid_len = strlen(SMEG_AP_SSID);
    apc.ap.channel = 1;
    apc.ap.max_connection = 2;
    apc.ap.authmode = WIFI_AUTH_WPA2_PSK;

    wifi_config_t wc = {0};
    if (s_has_creds) {
        strncpy((char *)wc.sta.ssid, ssid, sizeof wc.sta.ssid - 1);
        strncpy((char *)wc.sta.password, pass, sizeof wc.sta.password - 1);
        wc.sta.threshold.authmode = pass[0] ? WIFI_AUTH_WPA2_PSK : WIFI_AUTH_OPEN;
        esp_wifi_set_mode(WIFI_MODE_APSTA);
        esp_wifi_set_config(WIFI_IF_STA, &wc);
        strcpy(wifi_line, "WIFI ...");
        ip_line[0] = 0;
        wifi_state = 1;
    } else {
        esp_wifi_set_mode(WIFI_MODE_APSTA);
        strcpy(wifi_line, "AP " SMEG_AP_SSID);
        strcpy(ip_line, "192.168.4.1");
        wifi_state = 0;
    }
    esp_wifi_set_config(WIFI_IF_AP, &apc);
    bool want_wifi = wifi_state_load();
    if (want_wifi) {
        esp_wifi_start();
        s_wifi_on = 1;
        esp_err_t tpe = esp_wifi_set_max_tx_power(40);   // 10 dBm: curent de varf mai mic pe AP
        ESP_LOGI(TAG, "wifi tx 10dBm: %d", (int)tpe);
    } else {
        s_wifi_on = 0;
        wifi_state = 0;
        strcpy(wifi_line, "WIFI OFF");
        ip_line[0] = 0;
        ESP_LOGI(TAG, "wifi pornit TOT OFF (stare salvata)");
    }
    wifi_cfg_start_http();
}

void app_main(void)
{
    esp_err_t r = nvs_flash_init();
    if (r == ESP_ERR_NVS_NO_FREE_PAGES || r == ESP_ERR_NVS_NEW_VERSION_FOUND) {
        nvs_flash_erase();
        nvs_flash_init();
    }
    modlog_init();
    // zgomot de boot din biblioteci: doar avertismente/erori, ca inelul sa pastreze liniile utile
    esp_log_level_set("wifi_init", ESP_LOG_WARN);
    esp_log_level_set("phy_init", ESP_LOG_WARN);
    esp_log_level_set("wifi", ESP_LOG_WARN);
    esp_log_level_set("esp_netif_lwip", ESP_LOG_WARN);
    esp_log_level_set("tusb_desc", ESP_LOG_WARN);
    smeg_diag_init();
    ESP_LOGI(TAG, "SMEG USB modem starting v" SMEG_FW_VERSION_STR " reset=%s last=%s",
             smeg_reset_str(), smeg_prev_crumb());
    lcd_init();
    esp_netif_init();
    esp_event_loop_create_default();
    ppp_srv_init();
    ota_init();
    s_wifi_q = xQueueCreate(4, sizeof(int));
    xTaskCreate(wifi_ctl_task, "wifictl", 4096, NULL, 5, NULL);
    eem_sd_init();
    wifi_start();
    ble_srv_init();
    unit_proxy_start();
    ramwdt_start();

#if SMEG_USB_EEM
    eem_start();
    xTaskCreate(screen_task, "lcd", 4096, NULL, 5, NULL);
    ota_mark_valid();
    ESP_LOGI(TAG, "ready v" SMEG_FW_VERSION_STR " EEM (ota %d) heap=%u", SMEG_FW_VERSION, (unsigned)esp_get_free_heap_size());
    return;
#endif
    cdc_q = xQueueCreate(8, sizeof(cdc_msg_t));
    s_cdc_cfg_desc[15] = 0x01;   // IAD bFunctionProtocol = AT
    s_cdc_cfg_desc[24] = 0x01;   // CDC Control interface bInterfaceProtocol = AT
    tinyusb_config_t tusb_cfg = TINYUSB_DEFAULT_CONFIG();
    tusb_cfg.descriptor.full_speed_config = s_cdc_cfg_desc;
    ESP_ERROR_CHECK(tinyusb_driver_install(&tusb_cfg));
    tinyusb_config_cdcacm_t acm_cfg = {
        .cdc_port = TINYUSB_CDC_ACM_0,
        .callback_rx = &cdc_rx_cb,
        .callback_rx_wanted_char = NULL,
        .callback_line_state_changed = &cdc_line_cb,
        .callback_line_coding_changed = NULL,
    };
    ESP_ERROR_CHECK(tinyusb_cdcacm_init(&acm_cfg));

    xTaskCreate(cdc_task, "cdc", 4096, NULL, 10, NULL);
    xTaskCreate(screen_task, "lcd", 4096, NULL, 5, NULL);
    ota_mark_valid();
    ESP_LOGI(TAG, "ready v" SMEG_FW_VERSION_STR " (ota %d)", SMEG_FW_VERSION);
}
