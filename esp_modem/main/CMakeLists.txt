idf_component_register(
    SRCS "main.c" "ppp_srv.c" "ota.c" "wifi_cfg.c" "ble_srv.c" "modlog.c" "unit_proxy.c" "eem.c" "ramwdt.c"
    INCLUDE_DIRS "."
    EMBED_TXTFILES "our.html" "diag.html"
    REQUIRES json esp_tinyusb nvs_flash esp_wifi esp_event esp_netif lwip esp_lcd driver esp_timer esp_http_client esp_http_server app_update esp_app_format bt fatfs
)
