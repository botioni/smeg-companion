# SMEG+ Companion

Aplicații Android + pagina web pentru unitatea **Peugeot SMEG+** (MPC5121, vxWorks 6.7, browser QtWebKit 4.5 / WebKit 527, 800×480).

## Ce conține

| folder | descriere |
|---|---|
| `smeg_probe/` | proiect Gradle cu **două aplicații** |
| `smeg_probe/app` | **SMEG Companion** — codare/diagnostic (UP_Keys), telnet, export pagină pe USB, zone sigure |
| `smeg_probe/bridge` | **SMEG Bridge** — API local pentru pagină: notificări, baterie, semnal, NMEA, comenzi de navigare |
| `car.html` | pagina afișată pe unitate (sursă unică) |
| `our.html` | pagina pentru stick (generată: `B` = IP telefon, `PB` = build) |
| `preview_car.html`, `sim800.html` | simulatoare 800×480 (bară UI suprapusă, zonă sigură) |
| `sync_page.py` | copiază `car.html` în toate locațiile (stick + assets APK) |
| `ghidra_scripts/` | scripturi Ghidra pentru firmware |
| `tools_py/` | utilitare pentru formatul hărților |

## Build

```powershell
cd smeg_probe
$env:ANDROID_HOME="C:\Android\Sdk"
gradle assembleDebug
```

Rezultate: `app/build/outputs/apk/debug/app-debug.apk` și `bridge/build/outputs/apk/debug/bridge-debug.apk`.

## Pagina de pe unitate

- o singură sursă: `car.html`; după orice modificare rulează `python sync_page.py`;
- `our.html` are `B` (IP-ul telefonului prin Bluetooth PAN) și `PB` (build-ul paginii);
- fără resurse externe (fără internet); datele vin de la telefon prin API-ul local `:8080`.

## API Bridge (port 8080)

```text
/api/ping  /api/pageinfo  /api/pagehash  /api/status  /api/notifications
/api/commands  /api/last  /api/ack  /api/nmea  /api/diag  /api/if
/api/send?lat=..&lng=..&label=..      trimite o destinație către unitate
/api/report?msg=..                    raport de la pagină (debug navigare)
/api/sh?cmd=..&ms=..                  telnet către unitate (se poate opri din aplicație)
```

## Firmware / hărți

Nu sunt incluse în repo (sute de MB / GB): `SMEG_PLUS_UPG/`, `analysis_out/`, `out/`, proiecte Ghidra, `tools/`.
