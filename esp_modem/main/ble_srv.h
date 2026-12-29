#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

void ble_srv_init(void);
bool ble_srv_connected(void);
uint32_t ble_srv_count(void);
uint32_t ble_srv_age_ms(void);
size_t ble_srv_get_data(char *out, size_t outsz);
size_t ble_srv_get_public(char *out, size_t outsz);
size_t ble_srv_get_nf(char *out, size_t outsz);
uint32_t ble_srv_nf_ver(void);
void ble_srv_notify(const char *msg);
