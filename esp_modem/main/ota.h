#pragma once
#include <stddef.h>

void ota_init(void);
void ota_set_gateway(const char *gw_ip);
void ota_mark_valid(void);
void ota_get_status(char *buf, size_t n);
int  ota_version(void);
