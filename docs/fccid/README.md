# Documente FCC ID / ANATEL — SMEG+ (hardware)

Copie locală a dosarelor de omologare braziliene (ANATEL), găzduite oglindă pe
[fccid.io](https://fccid.io/ANATEL/00719-14-05386). Sunt singurele documente
oficiale cunoscute despre hardware-ul SMEG+; nu conțin firmware, chei sau scheme.

Descărcat: **2026-12-05**, prin browserul aplicației (fccid.io e în spatele unui
challenge Cloudflare, `curl` primește 403). Fișierele au fost aduse cu
`browser.files.get` (limită 5 MiB/transfer), apoi copiate aici.

## ANATEL 00719-14-05386 — SMEG+ Integrated (iV1, 5.x)

Model: `SMEG+I` · producător: Marelli Europe S.p.A · certificat NCC 15560/18 din
2014-03-03 · dosar publicat 2022-05-18.
Sursă: <https://fccid.io/ANATEL/00719-14-05386>

| Fișier | Pagini | Mărime | Relevanță | SHA-256 |
|---|---|---|---|---|
| `SMEG+I_HW_Technical_Datasheet_V1.pdf` | 43 | 3.95 MB | **principal** — specificația hardware Magneti Marelli, Rev 1, 14/10/13 | `29d4b841dff74bb8456a7774de0e5396112c751058da4fe50deca4b8e2cd0268` |
| `Certificado_Conformidade_Tecnica.pdf` | 2 | 1.09 MB | omologare (scan) | `f749cdc4659bf3eb642efb905864daf0c67131dde877ba18fda526264c0baa45` |
| `Certificado_Conformidade_Tecnica_M1.pdf` | 2 | 217 KB | certificat, text | `070cfed0ee888195f9a059bf1373349f544cff6aab50d4f7e7439cc970ad1661` |
| `Fotos_Externas.pdf` | 2 | 188 KB | fotos aparat | `f58709930fe47d7a5d30ce5471aa7bdfb16e60c44e787fb79d2a51b660597d35` |
| `Fotos_Externas_M1.pdf` | 3 | 225 KB | fotos aparat | `96d184fb8f872ba855232ee28cd7cf7679e92c8ffa5a7912fc822d43bc9b211b` |
| `Foto_Selo_Anatel.pdf` | 2 | 102 KB | etichetă omologare | `1cd277da79ecf4326eaa82c2f658660ec729bb4e46dc5f6a948341f91234d460` |

Text extras (căutabil): `SMEG+I_HW_Technical_Datasheet_V1.txt` (47 KB).

## ANATEL 02183-15-05386 — SMEG+ iV2 (6.x)

Model: `SMEG+I V2` · certificat 00089755 din 2015-06-10 · dosar publicat 2023-08-17.
Sursă: <https://fccid.io/ANATEL/02183-15-05386>

| Fișier | Pagini | Mărime | Relevanță | SHA-256 |
|---|---|---|---|---|
| `Manual_SMEG_I_V2.pdf` | 72 | 1.84 MB | ghid de utilizator (PT-BR), nu specificație tehnică | `3b902ecd0ebfdf803aecae53baebb6ffb66ee9d581c864f4b0f7fb8a3f281aaf` |
| `Manual_para_Referencia_SMEG_I_V2_Rev1.pdf` | 71 | 1.73 MB | ghid de utilizator (PT-BR), revizie | `b916a9c2eef4dda259012f1b42b3a2dfa3020cc5c59116684e4c164dda8f91c4` |
| `Certificado_Conformidade_Tecnica.pdf` | 3 | 225 KB | omologare | `70ba6d6938a2a05ca7580eaa4993070181943db1134c8bfb28d335fb6d0b4262` |
| `Fotos_Externas.pdf` | 3 | 136 KB | fotos aparat | `b69361d0b1e817d8409cc641b6343e9b81cb28a7b7e85c1a875e418fefb87711` |
| `Fotos_do_Selo_Anatel_SMEG_I_V2.pdf` | 1 | 125 KB | etichetă | `e912cc62f06920bce7359b7feb7fb4e6a41b081f65fea1d49d509812329b836b` |
| `Foto_do_Selo_Anatel_SMEG_I_V2_Rev1.pdf` | 2 | 124 KB | etichetă | `c24e15d53fd73fc840f2eea76893f0e72977a1188d585a0a47a57979321a1029` |

## Ce e util din datasheet (SMEG+ iV1)

- **CPU** MPC5121 la 396 MHz (nucleu e300 Power Architecture, 350–400 MHz),
  controller display integrat până la 1280×720.
- **Memorie**: 512 MB DDR2 la 200 MHz, NAND 4 GB (NFC), card µSD intern 16 GB
  (hartă + jukebox).
- **GPS**: 12 canale, SiRFstarIV.
- **Audio/radio**: 3 tunere diversity în jurul DSP-ului NXP **DIRANA2** + tunere
  analogice LeafDice; RDS + TMC; amplificator clasa AB 4×16 W; suport amplificator
  extern analogic (x4) sau digital prin CAN (x2).
- **Bluetooth**: modul Infineon **PBA31308**, HFP + A2DP, antenă imprimată sau
  externă (opțiune).
- **Video**: 1 pereche LVDS către TFT 7" 800×480 la 60 Hz; a doua pereche în
  opțiunile D1/D2; display DGT pe CAN High Speed.
- **Conectori**: 40 pini Molex 91905-1225, LVDS Rosenberger D4S10F-40MA5-A/D,
  USB Hirose GT17HM-4P-2DSA, FAKRA B (AM/FM1), G (FM2), D (BT), C (GPS),
  portocaliu (DAB); DAB doar pe versiunile B2/D2.
- **Rețea auto**: nod principal pe CAN Low Speed (comfort).

## Limitări importante

- PDF-ul datasheet-ului e **trunchiat**: 43 din 64 de pagini. Lipsesc paginile
  11–17, 19, 20, 22, 23, 47–49, 55–61 (probabil block diagram, pinout-uri
  complete, video extern, secțiunea radio/mecanică).
- Nu există firmware, symbol maps, chei sau teste RF în dosarul ANATEL.
- Datasheet-ul face referire la schema internă `Schematic MB800` — nu e publică.
- Document proprietate Magneti Marelli: păstrat local, nu se redistribuie.
