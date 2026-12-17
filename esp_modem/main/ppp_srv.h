#pragma once
#include <stdint.h>
#include <stddef.h>

void ppp_srv_init(void);
void ppp_srv_start(void);
void ppp_srv_input(const uint8_t *data, size_t len);
int  ppp_srv_running(void);
void ppp_srv_set_sta_netif(void *netif);
