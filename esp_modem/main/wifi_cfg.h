#pragma once
#include <stddef.h>
#include <stdbool.h>

#define SMEG_AP_SSID "SMEG-MODEM"
#define SMEG_AP_PASS "Sm3g!M0dem#2026"

bool wifi_cfg_load(char *ssid, size_t ssid_sz, char *pass, size_t pass_sz);
bool wifi_cfg_save(const char *ssid, const char *pass);
void wifi_cfg_clear(void);
void wifi_cfg_start_http(void);
void wifi_cfg_reboot_later(void);
int  wifi_cfg_screen_timeout(void);
bool wifi_cfg_set_screen_timeout(int sec);
bool wifi_cfg_get_bridge_host(char *out, size_t sz);
bool wifi_cfg_set_bridge_host(const char *host);

// pornire/oprire WiFi (AP/STA) prin comanda BLE din Bridge
void smeg_wifi_request(int on);
int smeg_wifi_is_on(void);

// display LCD: stins persistent / oglindire continut pentru pagina web
bool smeg_display_is_off(void);
void smeg_display_set_off(bool off);
void smeg_screen_compose(char *title, size_t tsz, char lines[6][96]);
