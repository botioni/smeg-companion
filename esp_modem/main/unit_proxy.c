// Proxy telnet: 0.0.0.0:2323 (WiFi AP / STA) -> unitate 10.0.0.2:23 (prin PPP peste USB)
#include <string.h>
#include <stdlib.h>
#include <errno.h>
#include <fcntl.h>
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "esp_log.h"
#include "lwip/sockets.h"
#include "unit_proxy.h"

static const char *TAG = "unitproxy";
#define PROXY_PORT 2323
#include "fw_ver.h"
#if SMEG_USB_EEM
#define UNIT_IP    "192.168.0.1"
#else
#define UNIT_IP    "10.0.0.2"
#endif
#define UNIT_PORT  23

static void proxy_conn_task(void *arg)
{
    int c = (int)(intptr_t)arg;
    int u = socket(AF_INET, SOCK_STREAM, 0);
    if (u < 0) { close(c); vTaskDelete(NULL); return; }
    struct sockaddr_in a;
    memset(&a, 0, sizeof a);
    a.sin_family = AF_INET;
    a.sin_port = htons(UNIT_PORT);
    a.sin_addr.s_addr = inet_addr(UNIT_IP);

    int flags = fcntl(u, F_GETFL, 0);
    if (flags >= 0) fcntl(u, F_SETFL, flags | O_NONBLOCK);
    int rc = connect(u, (struct sockaddr *)&a, sizeof a);
    if (rc < 0 && errno != EINPROGRESS) {
        ESP_LOGW(TAG, "connect %s:%d err %d", UNIT_IP, UNIT_PORT, errno);
        close(u); close(c); vTaskDelete(NULL); return;
    }
    if (rc < 0) {
        fd_set wf; FD_ZERO(&wf); FD_SET(u, &wf);
        struct timeval tv = { .tv_sec = 4, .tv_usec = 0 };
        int sr = select(u + 1, NULL, &wf, NULL, &tv);
        if (sr <= 0) {
            ESP_LOGW(TAG, "unit %s:%d timeout (PPP oprit?)", UNIT_IP, UNIT_PORT);
            close(u); close(c); vTaskDelete(NULL); return;
        }
        int err = 0; socklen_t el = sizeof err;
        getsockopt(u, SOL_SOCKET, SO_ERROR, &err, &el);
        if (err != 0) {
            ESP_LOGW(TAG, "connect failed err %d", err);
            close(u); close(c); vTaskDelete(NULL); return;
        }
    }
    if (flags >= 0) fcntl(u, F_SETFL, flags);
    ESP_LOGI(TAG, "proxy -> unit %s:%d OK", UNIT_IP, UNIT_PORT);

    uint8_t buf[1024];
    while (1) {
        fd_set rf; FD_ZERO(&rf); FD_SET(c, &rf); FD_SET(u, &rf);
        int maxfd = c > u ? c : u;
        // 30 min: xcopy de harta (sute MB) nu scoate nimic pe socket cat copiaza un fisier mare
        struct timeval tv = { .tv_sec = 1800, .tv_usec = 0 };
        int sr = select(maxfd + 1, &rf, NULL, NULL, &tv);
        if (sr < 0) break;
        if (sr == 0) { ESP_LOGI(TAG, "idle timeout"); break; }
        if (FD_ISSET(c, &rf)) {
            int n = recv(c, buf, sizeof buf, 0);
            if (n <= 0) break;
            int s = 0;
            while (s < n) { int w = send(u, buf + s, n - s, 0); if (w <= 0) goto done; s += w; }
        }
        if (FD_ISSET(u, &rf)) {
            int n = recv(u, buf, sizeof buf, 0);
            if (n <= 0) break;
            int s = 0;
            while (s < n) { int w = send(c, buf + s, n - s, 0); if (w <= 0) goto done; s += w; }
        }
    }
done:
    close(u);
    close(c);
    vTaskDelete(NULL);
}

static void proxy_srv_task(void *arg)
{
    int s = socket(AF_INET, SOCK_STREAM, 0);
    if (s < 0) { ESP_LOGE(TAG, "socket fail"); vTaskDelete(NULL); return; }
    int opt = 1;
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, &opt, sizeof opt);
    struct sockaddr_in a;
    memset(&a, 0, sizeof a);
    a.sin_family = AF_INET;
    a.sin_port = htons(PROXY_PORT);
    a.sin_addr.s_addr = htonl(INADDR_ANY);
    if (bind(s, (struct sockaddr *)&a, sizeof a) < 0) {
        ESP_LOGE(TAG, "bind %d err %d", PROXY_PORT, errno);
        close(s); vTaskDelete(NULL); return;
    }
    if (listen(s, 3) < 0) { close(s); vTaskDelete(NULL); return; }
    ESP_LOGI(TAG, "telnet proxy :%d -> %s:%d", PROXY_PORT, UNIT_IP, UNIT_PORT);
    while (1) {
        struct sockaddr_in ca; socklen_t cl = sizeof ca;
        int c = accept(s, (struct sockaddr *)&ca, &cl);
        if (c < 0) { vTaskDelay(pdMS_TO_TICKS(200)); continue; }
        if (xTaskCreate(proxy_conn_task, "uproxy", 4096, (void *)(intptr_t)c, 4, NULL) != pdPASS)
            close(c);
    }
}

void unit_proxy_start(void)
{
    xTaskCreate(proxy_srv_task, "uproxy_srv", 4096, NULL, 4, NULL);
}
