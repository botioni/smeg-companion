// PPP server over USB CDC-ACM (ATD*99#) using lwIP PPPoS + ESP-NETIF, NAPT to WiFi STA
#include <string.h>
#include "esp_log.h"
#include "esp_err.h"
#include "esp_event.h"
#include "esp_netif.h"
#include "esp_netif_ppp.h"
#include "lwip/ip4_addr.h"
#include "tinyusb_cdc_acm.h"
#include "ppp_srv.h"

static const char *TAG = "pppsrv";
static esp_netif_t *s_ppp;
static esp_netif_driver_base_t s_base;
static esp_netif_t *s_sta;
static volatile int s_running = 0;
static volatile int s_started = 0;

static esp_err_t ppp_transmit(void *h, void *buffer, size_t len)
{
    tinyusb_cdcacm_write_queue(TINYUSB_CDC_ACM_0, (const uint8_t *)buffer, len);
    tinyusb_cdcacm_write_flush(TINYUSB_CDC_ACM_0, 0);
    return ESP_OK;
}

static esp_err_t ppp_post_attach(esp_netif_t *netif, void *h)
{
    static esp_netif_driver_ifconfig_t drv = {
        .handle = NULL,
        .transmit = ppp_transmit,
        .transmit_wrap = NULL,
        .driver_free_rx_buffer = NULL,
        .driver_set_mac_filter = NULL,
    };
    drv.handle = h;
    s_base.netif = netif;
    return esp_netif_set_driver_config(netif, &drv);
}

static void ppp_event(void *arg, esp_event_base_t base, int32_t id, void *data)
{
    if (id == NETIF_PPP_PHASE_RUNNING) {
        s_running = 1;
        ESP_LOGI(TAG, "PPP RUNNING");
    } else if (id == NETIF_PPP_PHASE_DEAD || id == NETIF_PPP_PHASE_DISCONNECT ||
               id == NETIF_PPP_PHASE_TERMINATE || id == NETIF_PPP_CONNECT_FAILED) {
        s_running = 0;
        ESP_LOGW(TAG, "PPP stopped (%ld)", (long)id);
    } else {
        ESP_LOGI(TAG, "ppp event %ld", (long)id);
    }
}

void ppp_srv_init(void)
{
    s_base.post_attach = ppp_post_attach;
    esp_netif_config_t cfg = ESP_NETIF_DEFAULT_PPP();
    s_ppp = esp_netif_new(&cfg);
    if (!s_ppp) {
        ESP_LOGE(TAG, "esp_netif_new failed");
        return;
    }
    esp_netif_ppp_config_t pc;
    memset(&pc, 0, sizeof pc);
    pc.ppp_our_ip4_addr.addr = PP_HTONL(0x0A000001);    // 10.0.0.1
    pc.ppp_their_ip4_addr.addr = PP_HTONL(0x0A000002);  // 10.0.0.2
    pc.ppp_dns1_addr.addr = PP_HTONL(0x08080808);       // 8.8.8.8
    pc.ppp_dns2_addr.addr = PP_HTONL(0x01010101);       // 1.1.1.1
    pc.ppp_passive = true;
    pc.ppp_phase_event_enabled = true;
    pc.ppp_error_event_enabled = true;
    esp_err_t e = esp_netif_ppp_set_params(s_ppp, &pc);
    ESP_LOGI(TAG, "set_params=%d", e);
    esp_event_handler_instance_register(NETIF_PPP_STATUS, ESP_EVENT_ANY_ID, &ppp_event, NULL, NULL);
    e = esp_netif_attach(s_ppp, &s_base);
    ESP_LOGI(TAG, "attach=%d", e);
}

void ppp_srv_set_sta_netif(void *netif)
{
    s_sta = (esp_netif_t *)netif;
}

void ppp_srv_start(void)
{
    if (!s_ppp) return;
    if (!s_started) {
        s_started = 1;
        esp_netif_action_start(s_ppp, NULL, 0, NULL);
        ESP_LOGI(TAG, "ppp listen started");
    }
    if (s_sta) {
        esp_netif_napt_enable(s_sta);
        ESP_LOGI(TAG, "napt enabled on sta");
    }
}

void ppp_srv_input(const uint8_t *data, size_t len)
{
    if (!s_ppp || !len) return;
    esp_netif_receive(s_ppp, (void *)data, len, NULL);
}

int ppp_srv_running(void)
{
    return s_running;
}
