#!/usr/bin/env python3
"""Recalculeaza / verifica fisierele .inf pentru bazele zDB (gzunix) SMEG+.

Formatul .inf (din firmware, create_inf_file / check_crc_file):
  <4 hex>            CRC16 al corpului .inf (de la offset 4)
  <4 hex>            CRC16 al fisierului (0 la fisierele comprimate zDB)
  CRC_UNCOMPRESSED:<4 hex>   CRC16 al SQLite-ului decomprimat
  USIZE:<n>          dimensiunea SQLite-ului decomprimat
  SIZE:<n>           0 in fisierele noastre (dimensiune comprimata / flag)

CRC16 foloseste tabelele din vxWorks.bin (0x728678 = T0, 0x728778 = T1),
initial 0. Ordinea conteaza: hi_new = T0[b^hi] ^ lo; lo_new = T1[b^hi].

Exemple:
  python tools_py/zdb_checksum.py --verify SMEG_DB/TMP/browser.sqlite
  python tools_py/zdb_checksum.py --fix    SMEG_DB/TMP/browser.sqlite
  python tools_py/zdb_checksum.py --fix --gzip SMEG_DB/TMP/browser.sqlite
"""
import argparse
import gzip
import os
import sys
import zlib

T0_HEX = (
    "00dfbe617ca3c21dd30c6db2af7011ce"
    "8d5233ecf12e4f905e81e03f22fd9c43"
    "1ac5a47b66b9d807c91677a8b56a0bd4"
    "974829f6eb34558a449bfa2538e78659"
    "1fc0a17e63bcdd02cc1372adb06f0ed1"
    "924d2cf3ee31508f419eff203de2835c"
    "05dabb6479a6c718d60968b7aa7514cb"
    "885736e9f42b4a955b84e53a27f89946"
    "15caab7469b6d708c61978a7ba6504db"
    "984726f9e43b5a854b94f52a37e88956"
    "0fd0b16e73accd12dc0362bda07f1ec1"
    "825d3ce3fe21409f518eef302df2934c"
    "0ad5b46b76a9c817d90667b8a57a1bc4"
    "875839e6fb24459a548bea3528f79649"
    "10cfae716cb3d20dc31c7da2bf6001de"
    "9d4223fce13e5f804e91f02f32ed8c53"
)
T1_HEX = (
    "002b577caf84f8d3f6dda18a59720e25"
    "456e1239eac1bd96b398e4cf1c374b60"
    "8ba0dcf7240f73587d562a01d2f985ae"
    "cee599b2614a361d38136f4497bcc0eb"
    "be95e9c2113a466d48631f34e7ccb09b"
    "fbd0ac87547f03280d265a71a289f5de"
    "351e62499ab1cde6c3e894bf6c473b10"
    "705b270cdff488a386add1fa29027e55"
    "d4ff83a87b502c072209755e8da6daf1"
    "91bac6ed3e156942674c301bc8e39fb4"
    "5f740823f0dba78ca982fed5062d517a"
    "1a314d66b59ee2c9ecc7bb904368143f"
    "6a413d16c5ee92b99cb7cbe03318644f"
    "2f04785380abd7fcd9f28ea5765d210a"
    "e1cab69d4e651932173c406bb893efc4"
    "a48ff3d80b205c775279052efdd6aa81"
)


def _tables():
    t0 = bytes.fromhex(T0_HEX)
    t1 = bytes.fromhex(T1_HEX)
    if len(t0) != 256 or len(t1) != 256:
        raise ValueError("tabele CRC invalide")
    return t0, t1


T0, T1 = _tables()


def crc16(data: bytes) -> int:
    hi = lo = 0
    for b in data:
        idx = b ^ hi
        lo_new = T1[idx]
        hi_new = T0[idx] ^ lo
        lo, hi = lo_new, hi_new
    return (hi << 8) | lo


def raw_data(path: str) -> bytes:
    data = open(path, "rb").read()
    if data[:2] == b"\x1f\x8b":
        return gzip.decompress(data)
    return data


def make_inf(raw: bytes) -> str:
    body = "0000\nCRC_UNCOMPRESSED:%04x\nUSIZE:%d\nSIZE:0" % (crc16(raw), len(raw))
    return "%04x%s" % (crc16(body.encode("ascii")), body)


def verify(path: str) -> int:
    raw = raw_data(path)
    inf_path = path + ".inf"
    if not os.path.exists(inf_path):
        print("LIPSA .inf: %s" % inf_path)
        return 2
    text = open(inf_path, "r", encoding="ascii", errors="replace").read()
    expected = make_inf(raw)
    ok = True
    # self CRC
    if text[:4].lower() != expected[:4].lower():
        print("CRC .inf diferit: fisier=%s calculat=%s" % (text[:4], expected[:4]))
        ok = False
    # CRC_UNCOMPRESSED
    want = "CRC_UNCOMPRESSED:%04x" % crc16(raw)
    if want.lower() not in text.lower():
        print("CRC_UNCOMPRESSED diferit: lipseste %s" % want)
        ok = False
    # USIZE
    want_u = "USIZE:%d" % len(raw)
    if want_u.lower() not in text.lower():
        print("USIZE diferit: lipseste %s" % want_u)
        ok = False
    print(("OK " if ok else "FAIL ") + path + "  raw=%d  crc=%04x" % (len(raw), crc16(raw)))
    return 0 if ok else 1


def fix(path: str, do_gzip: bool) -> int:
    data = open(path, "rb").read()
    raw = gzip.decompress(data) if data[:2] == b"\x1f\x8b" else data
    inf = make_inf(raw)
    if do_gzip:
        with open(path, "wb") as f:
            # mtime=0 => fisier determinist
            with gzip.GzipFile(fileobj=f, mode="wb", mtime=0) as gz:
                gz.write(raw)
    open(path + ".inf", "w", encoding="ascii", newline="\n").write(inf)
    print("scris %s.inf  raw=%d  crc=%04x  gzip=%s" % (path, len(raw), crc16(raw), do_gzip))
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="Verifica/recalculeaza .inf pentru bazele zDB SMEG+")
    ap.add_argument("path", help="fisierul .sqlite (plain sau gzip)")
    ap.add_argument("--verify", action="store_true", help="verifica .inf existent")
    ap.add_argument("--fix", action="store_true", help="rescrie .inf (si optional gzip)")
    ap.add_argument("--gzip", action="store_true", help="recomprima DB-ul cu gzip inainte de .inf")
    args = ap.parse_args()
    if args.verify:
        return verify(args.path)
    if args.fix:
        return fix(args.path, args.gzip)
    raw = raw_data(args.path)
    print("raw=%d crc=%04x" % (len(raw), crc16(raw)))
    print(make_inf(raw))
    return 0


if __name__ == "__main__":
    sys.exit(main())
