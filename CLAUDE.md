# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Natura proiectului

Nu este o aplicație cu build/test/lint. Este un workspace de **reverse engineering** pentru unitatea Peugeot SMEG+ (SMEG+I, MPC5121 PowerPC, vxWorks 6.7, firmware 5.43.A.R2) — nu e repo git. Scopul: Android Auto/CarPlay și hărți recente pe SMEG-ul original. Documentația este în limba română; răspunde/scrie note în română.

Citește întâi `NOTES.md` (concluzii, căi A/B/C, surse) și `analysis_out/FORMAT_NOTES.md` (jurnal cronologic al decodării formatului hărților, "Update 1..5"; cel mai recent update = adevărul curent, cele vechi pot fi depășite). Continuă acel jurnal când descoperi ceva nou.

## Structura

- `SMEG UPG SoftWare 5.43.A.R2.7z` / `SMEG_PLUS_UPG/` — firmware-ul oficial și conținutul despachetat (`*.out` = binare vxWorks/ELF PowerPC, `*_ctrl.bin`, `.inf`, parțial `BSP`, `NAV`, `AUDIO_BT`, etc.). Tratează-le ca date read-only.
- `ghidra_project/` (SMEG_2020_09_18) și `ghidra_project_v2/` — proiecte Ghidra cu binarele importate. `tools/` conține Ghidra 11.4.3 și 12.2, mai multe JDK-uri; nu sunt în PATH.
- `ghidra_scripts/` — scripturi Java headless/GUI (`//@category SMEG`) care scriu rezultatul în `analysis_out/` (cale absolută hardcodată `C:\Users\user\smeg\analysis_out\...`). Exemple: `DecompAddrs.java <adrese hex fără 0x>` decompilează funcțiile care conțin adresele date → `analysis_out\decomp_<prima>.c`; `FindXrefsAndDecompile`, `FindMapParsers*`, `FindRsLzw`, `ListFuncs`, `DumpOverview`.
- `tools_py/` — scripturi Python pentru formatele de hartă: `rs_lzw.py`/`rs_lzw_fast.py`/`bulk_lzw.py` (decompresie LZW "RS"), `drl_*.py`/`drs_walk.py`/`map020_*.py` (rețea rutieră), `scc.py` (localități). Nu există matplotlib; `drl_plot.py` are rasterizator propriu.
- `analysis_out/` — ieșiri generate (overview-uri de binare, decompilări `.c`, PNG-uri, geojson) + `FORMAT_NOTES.md`. Se regenerează; nu edita manual fișierele `.c`/`.log`.
- `repos/` — clone externe: `SMEG_PLUS` (bousqi: VXWORKS.md, UPGRADE.md, smeg_reverse.txt), `smeg-rce` (+wiki), `psakey`, `openauto`, `aasdk` (Android Auto open-source pt. varianta hardware A). Nu le modifica.

## Rulare Ghidra

```powershell
tools\run_ghidra_debug.bat   # pornește Ghidra 12.2 GUI cu JDK, log în tools\ghidra_debug.log
```

Scripturile din `ghidra_scripts/` se rulează din Script Manager sau cu `analyzeHeadless` din `tools\ghidra_*_PUBLIC\support`, apoi se citește rezultatul din `analysis_out/`. Scripturile Python se rulează direct (`python tools_py\rs_lzw.py ...`), citind harta extrasă (ex. `map020\extracted\020`, în afara repo-ului curent; hărți locale în `C:\psamap`, doar schelet).

## Fapte de format care cer corelare între fișiere

- Hartă: `NNN.BIN` = gzip(tar); foldere de dale `NN_xx` (NN = cod țară zecimal, 49 = România). `*.LZW/*.TOP/*.S_C` = "RS" + antet, LZW MSB-first 9→10 biți cu realiniere pe octet la fiecare 1024 intrări (vezi `rs_lzw.py`).
- Georeferențiere: din decompilarea Ghidra (`C_NAV::ConvertRelativeUTMVectToRadWGSVect`) coordonatele sunt metri UTM relativi pe dale (1000 m / 16 km / 256 km), offset implicit E=x+50000, N=y+3100000, meridian central 10.2°; parametrii reali în `GeoCart.Geo` din `GRUPPO_4_ROOT.DAT`. Maparea punct-fișier → lat/lon e încă **nerezolvată** (vezi "Nerezolvat" în FORMAT_NOTES).
- Cheia de hărți se ocolește cu fișierul `SMEG_PLUS_UPG/DATA/Licence` (16 caractere).

## Memorie

Regulile din `~/.claude/CLAUDE.md` se aplică: engram (`mem_search`, `mem_save`, `mem_session_summary`) este memoria principală a proiectului `smeg`.
