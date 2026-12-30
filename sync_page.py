"""Sincronizeaza pagina unit (unit.html) in assets app/bridge si stick."""
import hashlib, re, subprocess, sys
from pathlib import Path

ROOT = Path(r"C:\Users\user\smeg")
UNIT_SRC = ROOT / "unit.html"
UNIT_APP = ROOT / "smeg_probe/app/src/main/assets/portal/unit.html"
UNIT_BRIDGE = ROOT / "smeg_probe/bridge/src/main/assets/portal/unit.html"
UNIT_STICK = ROOT / "STICK" / "our_unit.html"
PORTAL_SERVER = ROOT / "smeg_probe/bridge/src/main/java/ro/smegbridge/PortalServer.java"

def unit_build() -> int:
    m = re.search(r"UNIT_BUILD\s*=\s*(\d+)", PORTAL_SERVER.read_text(encoding="utf-8"))
    return int(m.group(1)) if m else 0

def render_served(base: str) -> str:
    s = re.sub(r"var B='[^']*';", "var B='';", base, count=1)
    return re.sub(r"var PB=\d+;", "var PB=0;", s, count=1)

def render_unit_stick(base: str) -> str:
    s = re.sub(r"var B='[^']*';", "var B='http://192.168.0.2:8080';", base, count=1)
    return re.sub(r"var PB=\d+;", "var PB=%d;" % unit_build(), s, count=1)

def md5(text: str) -> str:
    return hashlib.md5(text.encode("utf-8")).hexdigest()[:12]

def main() -> int:
    ub = UNIT_SRC.read_text(encoding="utf-8")
    targets = {
        UNIT_APP: render_served(ub),
        UNIT_BRIDGE: render_served(ub),
        UNIT_STICK: render_unit_stick(ub),
    }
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
    # actualizeaza si copia embed-uita in ESP + page_build.h (unit build)
    subprocess.run([sys.executable, str(ROOT / "esp_modem" / "make_page.py")], check=True)
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
