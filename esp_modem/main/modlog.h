#pragma once
#include <stddef.h>
#include <stdbool.h>

void modlog_init(void);
// inelul de loguri e optional: alocat pe heap doar cand e pornit (implicit oprit; la reboot revine oprit)
void modlog_set_enabled(bool on);
bool modlog_enabled(void);
size_t modlog_dump(char *out, size_t outsz);

// citire pe bucati (fara buffer mare): fereastra stabila + cursor
typedef struct { int start; int total; } modlog_win_t;
void modlog_win(modlog_win_t *w);
size_t modlog_read(const modlog_win_t *w, int *cursor, char *out, size_t outsz);

// diagnostic reset/crash: motivul resetului + ultimul pas (pastrat in NVS)
void smeg_diag_init(void);
void smeg_crumb(const char *s);
const char *smeg_reset_str(void);
const char *smeg_prev_crumb(void);
