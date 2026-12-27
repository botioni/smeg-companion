"""Sincronizeaza pagina din car.html in toate locurile unde o folosim.

Sursa unica: C:\\Users\\user\\smeg\\car.html
Ieșiri:
  - our.html                                  (stick: B absolut + PB)
  - smeg_probe\\app\\...\\assets\\portal\\dashboard.html   (B='')
  - smeg_probe\\bridge\\...\\assets\\portal\\dashboard.html (B='')

Rulare:
  python sync_page.py          -> scrie toate copiile si afiseaza hash-urile
  python sync_page.py --check  -> doar verifica daca sunt identice
"""
import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(r"C:\Users\user\smeg")
SRC = ROOT / "car.html"
STICK = ROOT / "our.html"
STICK_DIR = ROOT / "STICK" / "our.html"
APP = ROOT / "smeg_probe/app/src/main/assets/portal/dashboard.html"
BRIDGE = ROOT / "smeg_probe/bridge/src/main/assets/portal/dashboard.html"
UNIT_SRC = ROOT / "unit.html"
UNIT_APP = ROOT / "smeg_probe/app/src/main/assets/portal/unit.html"
UNIT_BRIDGE = ROOT / "smeg_probe/bridge/src/main/assets/portal/unit.html"
UNIT_STICK = ROOT / "STICK" / "our_unit.html"
PORTAL_SERVER = ROOT / "smeg_probe/bridge/src/main/java/ro/smegbridge/PortalServer.java"

B_PAN = "http://10.114.207.176:8080"


def page_build() -> int:
    m = re.search(r"PAGE_BUILD\s*=\s*(\d+)", PORTAL_SERVER.read_text(encoding="utf-8"))
    return int(m.group(1)) if m else 0


def render_stick(base: str) -> str:
    s = base
    s = re.sub(r"var B='[^']*';", "var B='%s';" % B_PAN, s, count=1)
    s = re.sub(r"var PB=\d+;", "var PB=%d;" % page_build(), s, count=1)
    return s


def render_served(base: str) -> str:
    s = base
    s = re.sub(r"var B='[^']*';", "var B='';", s, count=1)
    s = re.sub(r"var PB=\d+;", "var PB=0;", s, count=1)
    return s


def unit_build() -> int:
    m = re.search(r"UNIT_BUILD\s*=\s*(\d+)", PORTAL_SERVER.read_text(encoding="utf-8"))
    return int(m.group(1)) if m else 0


def render_unit_stick(base: str) -> str:
    s = re.sub(r"var B='[^']*';", "var B='http://192.168.0.2:8080';", base, count=1)
    return re.sub(r"var PB=\d+;", "var PB=%d;" % unit_build(), s, count=1)


def md5(text: str) -> str:
    return hashlib.md5(text.encode("utf-8")).hexdigest()[:12]


def main() -> int:
    base = SRC.read_text(encoding="utf-8")
    targets = {
        STICK: render_stick(base),
        STICK_DIR: render_stick(base),
        APP: render_served(base),
        BRIDGE: render_served(base),
    }
    if UNIT_SRC.exists():
        ub = UNIT_SRC.read_text(encoding="utf-8")
        targets[UNIT_APP] = render_served(ub)
        targets[UNIT_BRIDGE] = render_served(ub)
        # pagina de pe unitate citeste API-ul de la IP-ul fix al dongle-ului ESP
        targets[UNIT_STICK] = render_unit_stick(ub)

    if "--check" in sys.argv:
        ok = True
        for path, expected in targets.items():
            actual = path.read_text(encoding="utf-8") if path.exists() else ""
            same = md5(actual) == md5(expected)
            ok = ok and same
            print(("OK   " if same else "DIFF ") + str(path) + "  " + md5(actual) + " vs " + md5(expected))
        return 0 if ok else 1

    for path, text in targets.items():
        path.write_text(text, encoding="utf-8")
        print("scris", path, md5(text), len(text))

    print("PAGE_BUILD =", page_build())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
