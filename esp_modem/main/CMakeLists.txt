idf_component_register(
    SRCS "main.c" "ppp_srv.c"
    INCLUDE_DIRS "."
    REQUIRES esp_tinyusb nvs_flash esp_wifi esp_event esp_netif lwip esp_lcd driver esp_timer
)
