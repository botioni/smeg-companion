#pragma once
#include <stddef.h>

void modlog_init(void);
size_t modlog_dump(char *out, size_t outsz);

// diagnostic reset/crash: motivul resetului + ultimul pas (pastrat in NVS)
void smeg_diag_init(void);
void smeg_crumb(const char *s);
const char *smeg_reset_str(void);
const char *smeg_prev_crumb(void);
