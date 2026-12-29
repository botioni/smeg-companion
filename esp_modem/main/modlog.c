// Inel de loguri (ultimele linii ESP_LOG) pentru pagina web /api/logs.
// Optional: inelul (~7.7 KB) e alocat pe heap DOAR cat logurile sunt pornite din portal;
// implicit e OPRIT (si dupa reboot revine oprit), ca sa nu manance RAM degeaba.
// Pe consola UART se scrie mereu.
#include <stdio.h>
#include <stdarg.h>
#include <stdlib.h>
#include <string.h>
#include "freertos/FreeRTOS.h"
#include "freertos/semphr.h"
#include "esp_log.h"
#include "esp_timer.h"
#include "modlog.h"

#define LOG_LINES 48
#define LOG_LINE_LEN 128
#define LOG_STORE_LEN (LOG_LINE_LEN + 32)

static char (*s_lines)[LOG_STORE_LEN];   // NULL = loguri oprite (fara RAM ocupat)
static int s_head;      // urmatorul index de scriere
static int s_count;
static SemaphoreHandle_t s_mtx;
static char s_cur[LOG_LINE_LEN];
static size_t s_cur_len;
static int64_t s_t0;

bool modlog_enabled(void) { return s_lines != NULL; }

void modlog_set_enabled(bool on)
{
    if (on) {
        if (!s_lines) {
            char (*p)[LOG_STORE_LEN] = malloc((size_t)LOG_LINES * LOG_STORE_LEN);
            if (!p) return;   // fara memorie: ramane oprit
            memset(p, 0, (size_t)LOG_LINES * LOG_STORE_LEN);
            if (s_mtx) xSemaphoreTake(s_mtx, portMAX_DELAY);
            s_lines = p;
            s_head = 0; s_count = 0; s_cur_len = 0;
            s_t0 = esp_timer_get_time();
            if (s_mtx) xSemaphoreGive(s_mtx);
        }
    } else if (s_lines) {
        if (s_mtx) xSemaphoreTake(s_mtx, portMAX_DELAY);
        char (*old)[LOG_STORE_LEN] = s_lines;
        s_lines = NULL;
        s_head = 0; s_count = 0; s_cur_len = 0;
        if (s_mtx) xSemaphoreGive(s_mtx);
        free(old);
    }
}

static void push_line_locked(const char *text, size_t len)
{
    char clean[LOG_LINE_LEN];
    size_t o = 0;
    for (size_t i = 0; i < len && o + 1 < sizeof clean; i++) {
        unsigned char c = (unsigned char)text[i];
        if (c == 0x1b) {           // secventa ANSI ESC[...m
            if (i + 1 < len && text[i + 1] == '[') {
                i += 2;
                while (i < len && !((text[i] >= 'A' && text[i] <= 'Z') || (text[i] >= 'a' && text[i] <= 'z'))) i++;
            }
            continue;
        }
        if (c == '\r') continue;
        clean[o++] = (char)c;
    }
    clean[o] = 0;
    while (o > 0 && (clean[o - 1] == ' ' || clean[o - 1] == '\t')) clean[--o] = 0;

    int64_t ms = (esp_timer_get_time() - s_t0) / 1000;
    int idx = s_head;
    snprintf(s_lines[idx], LOG_STORE_LEN, "[%4lu.%03lu] %s",
             (unsigned long)(ms / 1000), (unsigned long)(ms % 1000), clean);
    s_head = (s_head + 1) % LOG_LINES;
    if (s_count < LOG_LINES) s_count++;
}

static void feed_char_locked(char c)
{
    if (c == '\n') {
        if (s_cur_len > 0) {
            push_line_locked(s_cur, s_cur_len);
            s_cur_len = 0;
        }
        return;
    }
    if (c == '\r') return;
    if (s_cur_len < sizeof(s_cur) - 1) s_cur[s_cur_len++] = c;
}

static int modlog_vprintf(const char *fmt, va_list args)
{
    char buf[256];
    va_list copy;
    va_copy(copy, args);
    int n = vsnprintf(buf, sizeof buf, fmt, args);
    va_end(args);
    if (n < 0) {
        va_end(copy);
        return 0;
    }
    // scrie si pe consola UART0
    vprintf(fmt, copy);
    va_end(copy);

    if (!s_mtx) return n;
    if (xSemaphoreTake(s_mtx, pdMS_TO_TICKS(20)) == pdTRUE) {
        if (s_lines) {
            size_t len = (size_t)n < sizeof buf ? (size_t)n : sizeof buf - 1;
            for (size_t i = 0; i < len; i++) feed_char_locked(buf[i]);
        }
        xSemaphoreGive(s_mtx);
    }
    return n;
}

void modlog_init(void)
{
    s_t0 = esp_timer_get_time();
    s_mtx = xSemaphoreCreateMutex();
    // default OPRIT: inelul se aloca doar la modlog_set_enabled(true) din portal
    esp_log_set_vprintf(&modlog_vprintf);
}

size_t modlog_dump(char *out, size_t outsz)
{
    if (!out || outsz < 2) return 0;
    size_t o = 0;
    if (s_mtx) xSemaphoreTake(s_mtx, portMAX_DELAY);
    if (s_lines) {
        int start = (s_count == LOG_LINES) ? s_head : 0;
        for (int k = 0; k < s_count && o + 2 < outsz; k++) {
            int idx = (start + k) % LOG_LINES;
            size_t l = strlen(s_lines[idx]);
            size_t avail = outsz - 1 - o;
            if (l > avail) l = avail;
            memcpy(out + o, s_lines[idx], l);
            o += l;
            if (o + 1 < outsz) out[o++] = '\n';
        }
    }
    out[o] = 0;
    if (s_mtx) xSemaphoreGive(s_mtx);
    return o;
}

void modlog_win(modlog_win_t *w)
{
    if (!w) return;
    if (s_mtx) xSemaphoreTake(s_mtx, portMAX_DELAY);
    w->total = s_lines ? s_count : 0;
    w->start = (s_lines && s_count == LOG_LINES) ? s_head : 0;
    if (s_mtx) xSemaphoreGive(s_mtx);
}

// Copiaza in `out` liniile complete de la cursorul `*cursor` cat incape in `outsz`
// (nu taie o linie; o ia in chunkul urmator). Returneaza bytes copiati; 0 = gata.
size_t modlog_read(const modlog_win_t *w, int *cursor, char *out, size_t outsz)
{
    if (!w || !cursor || !out || outsz < 2) return 0;
    size_t o = 0;
    if (s_mtx) xSemaphoreTake(s_mtx, portMAX_DELAY);
    while (s_lines && *cursor < w->total) {
        int idx = (w->start + *cursor) % LOG_LINES;
        size_t l = strlen(s_lines[idx]);
        size_t avail = outsz - 1 - o;
        if (l + 1 > avail) break;
        memcpy(out + o, s_lines[idx], l);
        o += l;
        out[o++] = '\n';
        (*cursor)++;
    }
    if (s_mtx) xSemaphoreGive(s_mtx);
    out[o] = 0;
    return o;
}
