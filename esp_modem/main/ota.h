#pragma once
#include <stddef.h>
#include <stdbool.h>

void ota_init(void);
void ota_set_gateway(const char *gw_ip);
void ota_mark_valid(void);
void ota_get_status(char *buf, size_t n);
int  ota_version(void);

// OTA direct prin AP (Bridge incarca bin-ul pe POST /api/ota)
bool ota_ap_begin(size_t len);
bool ota_ap_write(const void *data, size_t len);
bool ota_ap_finish(void);
void ota_ap_abort(void);
