#pragma once
#include <stdint.h>
#include <stddef.h>
#include <stdbool.h>

// Driver USB CDC-EEM (Ethernet peste USB) + netif lwIP 192.168.0.2/30 + HTTP :8080,
// ca "cheia conectata" PSA (psakey: VID 243a PID 0001).
void eem_start(void);
int  eem_mounted(void);
void eem_status_line(char *out, size_t n);
void eem_msc_status_line(char *out, size_t n);
int eem_auto_screen(void);
void eem_set_auto_screen(int on);
int eem_screen_state(void);
unsigned eem_screen_tries(void);
unsigned eem_screen_kim(void);
void eem_screen_test_request(void);
void eem_source_bt_request(int check_last);
void eem_diag_get(int *opened, unsigned *cmds, int *sd_ok, int *sd_err);
void eem_stats(uint32_t *rx, uint32_t *tx, uint32_t *echo, uint32_t *http);
int  eem_usb_test_mode(void);
void eem_set_usb_test_mode(int test);
int  eem_usb_iad_mode(void);
void eem_set_usb_iad(int on);
void eem_sd_init(void);
void eem_sd_lock(void);
void eem_sd_unlock(void);
bool eem_sd_ensure_locked(void);
bool eem_sd_reload(void);
