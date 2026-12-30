#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

void ble_srv_init(void);
void ble_srv_reset_bonds(void);   // sterge perechea BLE si deconecteaza
bool ble_srv_connected(void);
uint32_t ble_srv_count(void);
uint32_t ble_srv_age_ms(void);
size_t ble_srv_get_data(char *out, size_t outsz);
size_t ble_srv_get_public(char *out, size_t outsz);
size_t ble_srv_get_nfull(char *out, size_t outsz, uint32_t *ver);
void ble_srv_notify(const char *msg);
void ble_srv_ensure_adv(void);
