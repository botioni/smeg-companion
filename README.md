# SMEG+ Companion

**No Android Auto on SMEG+ — but your page can live there.** Two Android apps plus a web page that runs on the original screen of the **Peugeot SMEG+** head unit (MPC5121, vxWorks 6.7, QtWebKit 4.5 browser, 800×480).

On the car screen you get the phone's notifications, battery, signal, position and altitude — and you can send a destination from Google Maps straight into the unit's navigation.

![Page on the head unit](docs/page.png)

![Notification detail](docs/modal.png)

---

## The two applications

### SMEG Companion (`smeg_probe/app`)
Coding and diagnostics app. Does not need the car to be installed.

- **UP_Keys settings** — read/write the ~600 unit configuration keys (bool/int/float/string), with per-section explanations and search.
- **Telnet** to the vxWorks shell (port 23) — console, quick commands, system dumps.
- **Unit discovery** — finds the SMEG on the Bluetooth tethering network (ports 23 / 3333 / 20000).
- **Ports & services** — NMEA probe (3333), status service (20000), network checks.
- **Unit info** — firmware, VIN, component versions, maps.
- **Backup** — settings, database, copy to USB stick.
- **Page on the unit** — export `our.html` to USB, pick the phone IP, set safe margins (top/bottom/left/right).
- **Database import/export** — `.sqlite` with the configuration keys.

### SMEG Bridge (`smeg_probe/bridge`)
The local API that feeds the page. Runs as a foreground service, starts/stops automatically on Bluetooth.

- **Notifications** — reads Android notifications, keeps them in sync (including dismissal), app colours and grouping.
- **Battery & signal** — percentage, charging state, signal level (0–4).
- **NMEA** — reads the unit's GPS stream (port 3333): position, altitude, satellites.
- **Address** — reverse geocoding (Nominatim) when the unit reports no street.
- **Navigation commands** — receives a location (Google Maps share or API) and hands it to the page, which starts guidance.
- **Serves the page** — `dashboard.html` plus update hash (`/api/pagehash`) and page upload (`/api/setpage`).
- **Telnet proxy** — `/api/sh` to the unit shell (can be disabled with a switch).

---

## The page on the unit

- a single HTML file, **no external resources** (no internet, no images, no downloaded fonts);
- layout adapted to the unit: overlaid UI bar (top), unit button (left), adjustable margins;
- notification list with adaptive count (“+N notificari”), centered modal on tap;
- battery percentage inside the icon, signal bars, position + altitude;
- if the phone does not answer, the page stays visible and shows “Telefonul nu este conectat”.

Data flow:

```text
Google Maps (share)  ──►  Bridge (phone)  ──►  /api/commands  ──►  page on unit
                             ▲                                       │
                             └────────  notifications / status / NMEA ┘
```

---

## Install

1. Install **SMEG Companion** and **SMEG Bridge** on the phone.
2. In Bridge: start the bridge, allow notification access, pick the Bluetooth device that triggers auto-start.
3. In Companion: choose the phone IP (bt-pan) and **Export our.html to USB**.
4. Copy the file onto the unit (Companion → “Pune our.html de pe stick”) or open `http://<phone-ip>:8080/dashboard.html` directly.
5. On the unit: Internet → the page.

## Build

```powershell
cd smeg_probe
$env:ANDROID_HOME="C:\Android\Sdk"
gradle assembleDebug
```

Outputs: `app/build/outputs/apk/debug/app-debug.apk`, `bridge/build/outputs/apk/debug/bridge-debug.apk`.

## Layout

| path | content |
|---|---|
| `car.html` | page source (single source of truth) |
| `our.html`, `STICK/our.html` | page for the unit (`B` = phone IP, `PB` = page build) |
| `sync_page.py` | syncs `car.html` into every copy |
| `push_page.ps1` | writes the page into the unit over telnet (experimental) |
| `preview_car.html`, `sim800.html` | 800×480 simulators |
| `ghidra_scripts/`, `tools_py/` | firmware / map tooling |

## API (port 8080)

```text
/api/ping  /api/pageinfo  /api/pagehash  /api/status  /api/notifications
/api/commands  /api/last  /api/ack  /api/nmea  /api/place  /api/diag  /api/if
/api/send?lat=..&lng=..&label=..   send a destination to the unit
/api/report?msg=..                 page-side report (debug)
/api/sh?cmd=..&ms=..               telnet to the unit (switchable)
```

## Credits & sources

This project would not exist without the public reverse-engineering work of others. Documentation and protocol details were studied from:

- **[SMEG_PLUS](https://github.com/bousqi/SMEG_PLUS)** (bousqi) — `VXWORKS.md`, `UPGRADE.md`, `smeg_reverse.txt`; the most useful notes on the SMEG+ platform, upgrade format and services.
- **[smeg-rce](https://github.com/andrewleech/smeg-rce)** and its wiki — the SMEG+ RCE research, telnet/service details.
- **[psakey](https://github.com/andrewleech/psakey)** — PSA key/activation tooling (RT6/SMEG family).
- **[openauto](https://github.com/f1xpl/openauto)** and **[aasdk](https://github.com/f1xpl/aasdk)** — Android Auto head-unit side implementation (studied for the AA/CarPlay direction).
- **[Ghidra](https://ghidra-sre.org/)** — firmware decompilation.
- **[Nominatim / OpenStreetMap](https://nominatim.org/)** — optional reverse geocoding.
- **[PhantomJS](https://phantomjs.org/)** — rendering tests against an old WebKit engine (closest to the unit's QtWebKit 4.5).

Trademarks and product names belong to their respective owners.

## Disclaimer

See also **[LEGAL.md](LEGAL.md)** — intended use, interoperability, prohibited uses, GDPR and takedown contact.


**Proof of concept, for personal and educational use.** This project is unofficial and **is not affiliated with, endorsed or sponsored by** Peugeot, PSA, Stellantis or any automotive equipment manufacturer.

- any change made to the head unit (settings, files, configuration, firmware) is done **at your own risk**;
- it may **brick the unit**, void the warranty, cause unexpected behaviour or data loss;
- the software is provided **“as is”**, without warranty of any kind, express or implied;
- the authors **accept no liability** for direct or indirect damages resulting from its use;
- use it only on devices you own; respect local law and traffic safety rules — **do not interact with the app while driving**;
- displayed data (notifications, GPS, VIN, configuration) stays on your devices; nothing is sent outside the local network except optional geocoding (Nominatim/OSM).
