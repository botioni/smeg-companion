# SMEG+ Companion (SmegProbe 1.1)

Aplicatie Android (fara root) pentru unitatea Peugeot SMEG+.

## Tab-uri

- **Acasa** ??? stare Bluetooth / PAN / unitate, cautare automata sau manuala cu bara de progres,
  conectare automata dupa gasirea IP-ului, rezumat setari, firmware, VIN.
- **Setari** ??? bazele `UP_Keys` citite din snapshot sau dintr-un fisier ales manual.
  - mod simplu: 5 categorii (Internet, Bluetooth & telefon, Navigatie & trafic,
    Afisaj/sunet/radio, Vehicul/limite/parcare), etichete si explicatii pentru utilizator;
  - mod tehnic: toate cele 588 chei brute, grupate pe sec??iuni, cu cautare;
  - valorile sunt doar de vizualizare in aceasta versiune.
- **Info** ??? firmware (TB_SW, BSP, U-Boot, Renesas, GUI), CD raportat, VIN decodat,
  versiunile componentelor, citirea versiunilor de harta de pe unitate.
- **Avansat** ??? conectare manuala, scanare porturi 23/21/80/3333/20000, probe brute,
  consola telnet, import baza, copiere baze pe stick, dump, backup setari/harta, jurnal.

Jurnalul se scrie in `Android/data/ro.smegprobe/files/`; nu este afisat in tab-urile normale.

## Build

```powershell
$env:ANDROID_HOME="C:\Android\Sdk"
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.11.1-bin\bpt9gzteqjrbo1mjrsomdt32c\gradle-8.11.1\bin\gradle.bat" assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk` (versionCode 33, versionName 1.7-full (lite: 26 / 1.6-lite)).

## Scriere in baze (analiza)

Vezi `../analysis_out/DB_WRITE_MAP.md` si CSV-urile `up_keys_write_map.csv` /
`sw_options_write_map.csv`. Aplicatia 1.2 are in **Avansat ??? Testeaza API scriere (lkup)**
pentru a confirma daca unitatea expune `doSetUPKey*` / `doGetUPKey`.
`tools_py/zdb_checksum.py` verifica/recalculeaza `.inf` (CRC16 + USIZE) pentru zDB.

## Date

Snapshot-ul din `app/src/main/assets/db/` provine din `../smegbackup/SMEG_DB` (vezi
`../smegbackup/README.md`). AGP reimpacheteaza `assets/db/*.sqlite.gz` ca
`assets/db/*.sqlite`; loader-ul accepta ambele variante (gzip sau SQLite simplu).
Explicatiile sunt in `assets/dict.json` si `Labels.java`.

## Ce nu face

- Nu porneste DUN/PPP si nu modifica unitatea.
- Nu scrie in bazele SQLite (editarea poate fi adaugata ulterior, prin telnet).









