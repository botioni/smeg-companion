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


## OTA prin Bridge

Firmware-ul se poate actualiza de pe telefon, prin Bridge (fara cablu):

- Bridge serveste `GET /api/fw/check?v=<versiunea ESP>` (JSON `version`, `size`, `url`)
  si `GET /fw/smeg_modem.bin` din assets-ul APK-ului (`assets/fw/`).
- ESP-ul intreaba Bridge la fiecare `SMEG_OTA_POLL_S` secunde (implicit 30 s) si,
  daca versiunea din Bridge e mai mare decat `SMEG_FW_VERSION` (`main/fw_ver.h`),
  descarca bin-ul si il scrie in cealalta partitie OTA (`ota_0`/`ota_1`), apoi reboot.
- Adresa Bridge: implicit **gateway-ul WiFi** (pe hotspot Android = telefonul,
  `192.168.43.1`); se poate forta din `menuconfig` -> `SMEG_BRIDGE_HOST`.
- Rollback activ: daca firmware-ul nou nu ajunge la `ota_mark_valid()` (crash),
  bootloader-ul revine la versiunea anterioara.
- Pe LCD apare starea: `OTA: verific bridge`, `OTA: v2 la zi`, `OTA: descarc 45%`,
  `OTA: gata, reboot`, `OTA: eroare`.

### Cum publici un firmware nou

1. Creste `SMEG_FW_VERSION` in `esp_modem/main/fw_ver.h` (ex. 2 -> 3).
2. `powershell -File esp_modem/build.ps1` (build + `build/smeg_modem_merged.bin`).
3. `python sync_fw.py` (copiaza `smeg_modem.bin` + `manifest.txt` in assets Bridge).
4. Rebuild Bridge APK si instaleaza-l pe telefon; ESP-ul se actualizeaza OTA la
   urmatorul poll dupa ce e conectat la WiFi-ul telefonului.

Partitii: `otadata` + `ota_0` (0x20000, 1.875 MB) + `ota_1` (0x200000, 1.875 MB).


## AP direct (setari / OTA de pe telefon)

AP-ul `SMEG-MODEM` (parola `smeg1234`, IP `192.168.4.1`) ramane pornit mereu:
- `GET /` - pagina HTML de configurare (WiFi STA, bridge host, timeout display).
- `GET /api/status` - JSON: `fw`, `fw_str`, `sta`, `ssid`, `ip`, `gw`, `bridge`, `ppp`, `usb`, `ota`.
- `GET /api/settings` - JSON setari curente; cu parametrii `ssid`, `pass`, `timeout`, `bridge` le salveaza in NVS.
- `POST /api/ota` (body = `smeg_modem.bin`) - OTA direct prin AP (scrie in cealalta partitie si reporneste).
- `POST /api/upload?dir=<folder>&name=<fisier>` - scrie un fisier pe cardul SD (streaming, 4 KB bucati).
- `GET /api/files?dir=<folder>` - listeaza JSON fisierele din folderul de pe card.
- `GET /api/sd_reload` (v0.76+) - remonta FATFS de la zero (dupa scrieri MSC ale unitatii pe `/bd0`)
  si intoarce `{"ok":..,"sd":..,"err":..,"total":..,"free":..}`.

Bridge 10.40 are butonul **"Modem ESP (WiFi AP): setari / OTA"**: cere telefonului sa se
conecteze la `SMEG-MODEM` (Android `WifiNetworkSpecifier` + dialog de confirmare), citeste
`/api/status`, salveaza WiFi-ul telefonului in ESP si urca firmware-ul din APK pe `/api/ota`
daca versiunea din APK e mai mare. Daca telefonul nu reuseste sa se conecteze, ofera buton
"Deschide setarile WiFi ale telefonului".


## BLE (Bridge <-> ESP, fara hotspot)

- ESP32-S3 ruleaza NimBLE GATT server, nume **`SMEG-BRIDGE`**.
- Serviciu `6e400001-b5a3-f393-e0a9-e50e24dcca9e`:
  - RX `6e400002-...` (write / write-no-rsp): Bridge trimite linii JSON terminate cu `\n`;
  - TX `6e400003-...` (notify/read): ESP poate trimite comenzi/raspunsuri.
- ESP pastreaza ultimul JSON primit in cache si il expune la `GET /api/phone`
  (`{"ble":1,"count":N,"age_ms":..,"data":{...}}`) pe portul 80 (AP si PPP).
- `/api/status` include `ble` (0/1) si `ble_count`.
- Bridge 10.41: `EspBle` cauta `SMEG-BRIDGE`, se conecteaza, cere MTU 247 si trimite
  la 3 s un JSON compact (baterie, charging, semnal, sumar notificari, comenzi, ts).
  Porneste/opreste odata cu serviciul Bridge; starea apare in aplicatie (`BLE: conectat/caut`).


## Pagina web pe AP (v0.6)

`http://192.168.4.1/` - dashboard modern (dark, responsive, fara resurse externe):
- stare live: fw/build/uptime/heap, STA/IP/gateway/RSSI, Bridge, PPP/USB, BLE+pachete, OTA;
- formular WiFi telefon (SSID/parola), bridge host, timeout display; salvare/sters WiFi;
- **Scaneaza WiFi** (`GET /api/scan`) - lista retelelor cu RSSI/canal, click pune SSID-ul;
- **Loguri modem** (`GET /api/logs`) - ultimele 120 linii ESP_LOG live (inel in RAM, timestamp),
  utili pentru debug AT/PPP/WiFi/BLE/OTA;
- `/api/status` extins cu `build`, `rssi`, `ch`, `uptime_s`, `heap`.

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
| `main/ota.c/.h` | OTA prin Bridge (HTTP + esp_ota) |
| `main/fw_ver.h` | `SMEG_FW_VERSION` (creste la fiecare firmware) |
| `main/ppp_srv.c/.h` | PPP server (lwIP PPPoS) + NAPT |
| `main/Kconfig.projbuild` | optiuni SSID/parola/timeout |
| `sdkconfig.defaults` | target esp32s3, PPP server, IP_FORWARD, NAPT |
| `partitions.csv` | nvs + otadata + ota_0 + ota_1 (1.875 MB fiecare) |

## Nu se publica

`build/`, `managed_components/`, `sdkconfig` (generate local).
