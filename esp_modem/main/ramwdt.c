// RAM watchdog: verifica periodic heap-ul liber.
// - sub RAM_LOW: opreste logurile din RAM (~7.7 KB) si stinge ecranul (elibereaza framebuffer-ul, ~25.6 KB)
// - sub RAM_CRIT, de RAM_CRIT_HITS ori la rand: reboot controlat (porneste cu heap curat)
#include <stddef.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "esp_system.h"
#include "esp_timer.h"
#include "modlog.h"
#include "ramwdt.h"

static const char *TAG = "ramwdt";
extern void smeg_screen_force_off(void);
extern void smeg_crumb(const char *s);

#define RAM_LOW        24576   // 24 KB: eliberam logurile din RAM + framebuffer-ul LCD
#define RAM_CRIT        8192   // 8 KB: sub asta, de 3 ori la rand, consideram memoria pierduta
#define RAM_CRIT_HITS      3
#define RAM_PERIOD_MS   5000

static void ramwdt_task(void *arg)
{
    (void)arg;
    int crit = 0;
    // lasam sistemul sa porneasca (BLE/WiFi/SD) inainte de prima verificare
    vTaskDelay(pdMS_TO_TICKS(15000));
    for (;;) {
        size_t freeb = esp_get_free_heap_size();
        if (freeb < RAM_LOW) {
            if (modlog_enabled()) {
                modlog_set_enabled(false);   // elibereaza inelul (~7.7 KB)
                ESP_LOGW(TAG, "RAM jos: %u B -> opresc logurile din RAM", (unsigned)freeb);
                freeb = esp_get_free_heap_size();
            }
            if (freeb < RAM_LOW) {
                // framebuffer-ul LCD (25.6 KB) se elibereaza in screen_task la urmatorul tick
                smeg_screen_force_off();
            }
        }
        size_t f2 = esp_get_free_heap_size();
        if (f2 < RAM_CRIT) {
            if (++crit >= RAM_CRIT_HITS) {
                ESP_LOGE(TAG, "RAM critic: %u B -> reboot", (unsigned)f2);
                smeg_crumb("ramlow");
                vTaskDelay(pdMS_TO_TICKS(100));
                esp_restart();
            }
        } else {
            crit = 0;
        }
        vTaskDelay(pdMS_TO_TICKS(RAM_PERIOD_MS));
    }
}

void ramwdt_start(void)
{
    xTaskCreate(ramwdt_task, "ramwdt", 3072, NULL, 2, NULL);
}
