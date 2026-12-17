# SMEG USB Modem (ESP32-S3 / LilyGO T-Dongle-S3)

Firmware care emuleaza stick-ul de comunicatie PSA: se prezinta unitatii SMEG+
ca un **modem 3G pe USB serial (CDC-ACM)** si ii da internet prin **PPP** + **NAPT**
prin WiFi-ul propriu (STA).

## Ce face

- **USB CDC-ACM** (TinyUSB) - port serial virtual, ca un modem.
- **Responder AT**: `AT`, `ATE0/1`, `ATI`, `AT+CGMI/CGMM/CGMR/CGSN`, `AT+CSQ`,
  `AT+CREG?`, `AT+CGREG?`, `AT+CEREG?`, `AT+COPS?`, `AT+CPIN?`, `AT+CFUN`,
  `AT+CGATT?`, `AT+CGDCONT=...`, `AT+CGACT`, `ATD*99#` -> `CONNECT`, `ATH`.
- **PPP server** (lwIP PPPoS + esp_netif PPP server):
  - ESP32 = `10.0.0.1`, unitatea primeste `10.0.0.2`;
  - DNS: `8.8.8.8`, `1.1.1.1`;
  - pornit la `ATD*99#` (`ppp_passive` + `ppp_listen`).
- **NAPT** pe interfata WiFi STA (`esp_netif_napt_enable`) - unitatea iese pe net prin WiFi.
- **Display ST7735 160x80** (T-Dongle-S3): `USB`, `AT:<n> <cmd>`, `PPP: OFF/START../RUNNING`, `WIFI <ip>`;
  backlight se stinge dupa 180 s (configurabil) si se reaprinde la trafic AT/USB.

## Pinout T-Dongle-S3 (folosit)

| semnal | GPIO |
|---|---|
| LCD MOSI (SDA) | 3 |
| LCD SCLK | 5 |
| LCD CS | 4 |
| LCD DC | 2 |
| LCD RST | 1 |
| LCD BL | 38 |

## Build

Necesita **ESP-IDF v5.5** (testat cu 5.5.6) si `IDF_PATH` setat (ex. `C:\Espressif\esp-idf`).

```powershell
# din folderul esp_modem
. C:\Espressif\esp-idf\export.ps1
idf.py set-target esp32s3
idf.py build
```

Sau direct:

```powershell
powershell -File build.ps1          # build
powershell -File build.ps1 flash    # build + flash + monitor
```

Rezultat: `build/smeg_modem.bin` (partiţie factory 3 MB din `partitions.csv`).

## Configurare WiFi (pentru NAT)

```powershell
idf.py menuconfig
# SMEG Modem -> SMEG_WIFI_SSID / SMEG_WIFI_PASS
# SMEG Modem -> SMEG_SCREEN_TIMEOUT_S (implicit 180)
```

Fara SSID, PPP-ul functioneaza local (unitatea primeste 10.0.0.2), dar fara internet.

## Cum se foloseste in masina

1. Dongle-ul se baga in portul USB al unitatii (alimentat de unitate).
2. Unitatea il vede ca modem (`USB 3G`) si apeleaza `ATD*99#` -> PPP -> primeste `10.0.0.2`.
3. ESP32-ul este conectat la WiFi (hotspot-ul telefonului / router) si face NAPT.
4. Telefonul (Bridge) poate fi contactat prin reteaua WiFi - pagina unitatii poate folosi o adresa fixa.

## Structura

| fisier | rol |
|---|---|
| `main/main.c` | USB CDC-ACM, responder AT, display, WiFi STA |
| `main/ppp_srv.c/.h` | PPP server (lwIP PPPoS) + NAPT |
| `main/Kconfig.projbuild` | optiuni SSID/parola/timeout |
| `sdkconfig.defaults` | target esp32s3, PPP server, IP_FORWARD, NAPT |
| `partitions.csv` | nvs + phy + factory 3 MB |

## Nu se publica

`build/`, `managed_components/`, `sdkconfig` (generate local).
