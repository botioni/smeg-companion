"""Copiaza firmware-ul ESP in assets Bridge (pentru OTA prin Bridge).

Sursa: esp_modem/build/smeg_modem.bin + esp_modem/main/fw_ver.h (SMEG_FW_VERSION)
Destinatie: smeg_probe/bridge/src/main/assets/fw/smeg_modem.bin + manifest.txt

Dupa rulare: build Bridge APK -> ESP-ul se actualizeaza singur OTA (poll la 30 s).
"""
import hashlib
import re
from pathlib import Path

ROOT = Path(r"C:\Users\user\smeg")
SRC = ROOT / "esp_modem" / "build" / "smeg_modem.bin"
VER_H = ROOT / "esp_modem" / "main" / "fw_ver.h"
DST = ROOT / "smeg_probe" / "bridge" / "src" / "main" / "assets" / "fw"


def main() -> int:
    if not SRC.exists():
        print("Lipseste", SRC, "- ruleaza intai build in esp_modem")
        return 1
    m = re.search(r"#define\s+SMEG_FW_VERSION\s+(\d+)", VER_H.read_text(encoding="utf-8"))
    if not m:
        print("Nu gasesc SMEG_FW_VERSION in", VER_H)
        return 1
    ver = int(m.group(1))
    data = SRC.read_bytes()
    DST.mkdir(parents=True, exist_ok=True)
    (DST / "smeg_modem.bin").write_bytes(data)
    sha = hashlib.sha256(data).hexdigest()
    (DST / "manifest.txt").write_text(
        f"version={ver}\nsize={len(data)}\nsha256={sha}\n", encoding="utf-8")
    print(f"fw v{ver} -> {DST} ({len(data)} bytes, sha256 {sha[:12]})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
