#pragma once
#include <stddef.h>
#include <stdbool.h>

#define SMEG_AP_SSID "SMEG-MODEM"
#define SMEG_AP_PASS "smeg1234"

bool wifi_cfg_load(char *ssid, size_t ssid_sz, char *pass, size_t pass_sz);
bool wifi_cfg_save(const char *ssid, const char *pass);
void wifi_cfg_clear(void);
void wifi_cfg_start_http(void);
void wifi_cfg_reboot_later(void);
