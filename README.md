# SMEG+ Companion

**Android Auto nu există pe SMEG+ — dar pagina ta poate.** Un pachet de două aplicații Android plus o pagină web care rulează pe ecranul original al unității **Peugeot SMEG+** (MPC5121, vxOS 6.7, browser QtWebKit 4.5, 800×480).

Pe ecranul mașinii vezi notificările telefonului, bateria, semnalul, poziția și altitudinea — și poți trimite o destinație din Google Maps direct în navigația unității.

![Pagina pe unitate](docs/page.png)

![Detaliu notificare](docs/modal.png)

---

## Cele două aplicații

### SMEG Companion (`smeg_probe/app`)
Aplicația de codare și diagnostic. Nu are nevoie de mașină pentru a fi instalată.

- **Setări UP_Keys** — citește/scrie cele ~600 de chei de configurare ale unității (bool/int/float/string), cu explicații pe secțiuni și căutare.
- **Telnet** către shell-ul vxWorks (port 23) — consolă, comenzi rapide, dump de sistem.
- **Scanare unitate** — găsește SMEG-ul în rețeaua de tethering Bluetooth (porturi 23 / 3333 / 20000).
- **Porturi & servicii** — probe NMEA (3333), status (20000), verificări de rețea.
- **Info unitate** — firmware, VIN, versiuni componente, hărți.
- **Backup** — setări, bază de date, copiere pe stick.
- **Pagina pe unitate** — exportă `our.html` pe USB, alege IP-ul telefonului, setează zonele sigure (sus/jos/stânga/dreapta).
- **Import/export bază** — `.sqlite` cu cheile de configurare.

### SMEG Bridge (`smeg_probe/bridge`)
API-ul local care hrănește pagina. Rulează ca serviciu de prim-plan, pornește/oprește automat pe Bluetooth.

- **Notificări** — citește notificările Android, le ține sincronizate (inclusiv ștergerea lor), grupare pe aplicații, culori.
- **Baterie & semnal** — procent, încărcare, nivel semnal (0–4).
- **NMEA** — citește fluxul GPS de pe unitate (port 3333): poziție, altitudine, sateliți.
- **Adresă** — reverse geocoding (Nominatim) când unitatea nu dă strada.
- **Comenzi de navigare** — primește o locație (share din Google Maps sau API) și o trimite paginii, care pornește ghidarea.
- **Servește pagina** — `dashboard.html` + actualizări (`/api/pagehash`), plus upload de pagină (`/api/setpage`).
- **Telnet proxy** — `/api/sh` către shell-ul unității (poate fi oprit dintr-un comutator).

---

## Pagina de pe unitate

- un singur fișier HTML, **fără resurse externe** (fără internet, fără imagini, fără fonturi descărcate);
- layout adaptat ecranului: bară UI suprapusă (sus), butonul unității (stânga), margini reglabile;
- notificări cu listă adaptivă („+N notificari"), modal centrat la atingere;
- baterie cu procent în iconiță, bare de semnal, poziție + altitudine;
- dacă telefonul nu răspunde, pagina rămâne afișată și scrie „Telefonul nu este conectat".

Fluxul de date:

```text
Google Maps (share)  ──►  Bridge (telefon)  ──►  /api/commands  ──►  pagina din unitate
                              ▲                                        │
                              └──────────  notificări / status / NMEA ─┘
```

---

## Instalare

1. Instalează **SMEG Companion** și **SMEG Bridge** pe telefon.
2. În Bridge: pornește bridge-ul, permite accesul la notificări, alege unitatea Bluetooth care declanșează pornirea automată.
3. În Companion: alege IP-ul telefonului (bt-pan) și **Exportă our.html pe USB**.
4. Copiază fișierul în unitate (Companion → „Pune our.html de pe stick") sau deschide direct `http://<IP-telefon>:8080/dashboard.html`.
5. Pe unitate: Internet → pagina.

## Build

```powershell
cd smeg_probe
$env:ANDROID_HOME="C:\Android\Sdk"
gradle assembleDebug
```

Rezultate: `app/build/outputs/apk/debug/app-debug.apk`, `bridge/build/outputs/apk/debug/bridge-debug.apk`.

## Structura

| cale | conținut |
|---|---|
| `car.html` | sursa paginii (unică) |
| `our.html`, `STICK/our.html` | pagina pentru unitate (B = IP telefon, PB = build) |
| `sync_page.py` | sincronizează `car.html` în toate copiile |
| `push_page.ps1` | scrie pagina în unitate prin telnet (experimental) |
| `preview_car.html`, `sim800.html` | simulatoare 800×480 |
| `ghidra_scripts/`, `tools_py/` | unelte pentru firmware/hărți |

## API (port 8080)

```text
/api/ping  /api/pageinfo  /api/pagehash  /api/status  /api/notifications
/api/commands  /api/last  /api/ack  /api/nmea  /api/place  /api/diag  /api/if
/api/send?lat=..&lng=..&label=..   trimite o destinație către unitate
/api/report?msg=..                 raport de la pagină
/api/sh?cmd=..&ms=..               telnet către unitate (oprire din aplicație)
```

## Notă

Repository-ul **nu conține firmware, hărți sau binare** ale unității (sute de MB / GB). Tot ce ține de reverse engineering (proiecte Ghidra, ieșiri de analiză) rămâne local.

---

## Disclaimer

**Proof of concept, pentru uz personal si educational.** Proiectul este neoficial si **nu este afiliat, aprobat sau sponsorizat** de Peugeot, PSA, Stellantis sau vreun producator de echipamente auto.

- orice modificare facuta asupra unitatii (setari, fisiere, configuratie, firmware) se face **pe propriul risc**;
- poate duce la **blocarea unitatii (brick)**, pierderea garantiei, comportament neasteptat sau pierderea de date;
- codul este oferit **„ca atare"**, fara garantii de niciun fel, explicite sau implicite;
- autorii **nu isi asuma nicio raspundere** pentru daune directe sau indirecte rezultate din folosire;
- foloseste doar pe dispozitive pe care le detii; respecta legislatia locala si regulile de siguranta rutiera — **nu interactiona cu aplicatia in timpul mersului**;
- datele afisate (notificari, GPS, VIN, configuratie) raman pe dispozitivele tale; nu sunt trimise nicaieri in afara retelei locale, cu exceptia geocodarii (Nominatim/OSM), care este opzionala.
