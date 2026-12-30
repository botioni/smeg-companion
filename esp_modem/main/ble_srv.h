#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#define BLE_SRV_PIN 424242   // PIN static de imperechere BLE (afisat in portalul ESP)
void ble_srv_init(void);
int ble_srv_pin(void);
void ble_srv_reset_bonds(void);   // sterge toate perechile BLE si deconecteaza
bool ble_srv_connected(void);
uint32_t ble_srv_count(void);
uint32_t ble_srv_age_ms(void);
size_t ble_srv_get_data(char *out, size_t outsz);
size_t ble_srv_get_public(char *out, size_t outsz);
size_t ble_srv_get_nfull(char *out, size_t outsz, uint32_t *ver);
void ble_srv_notify(const char *msg);
