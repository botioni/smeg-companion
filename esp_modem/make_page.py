"""Genereaza pagina unit servita de ESP: main/our.html, main/diag.html si main/page_build.h."""
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN = Path(__file__).resolve().parent / "main"
SRC = ROOT / "smeg_probe/bridge/src/main/java/ro/smegbridge"

portal = (SRC / "PortalServer.java").read_text(encoding="utf-8")
unit_build = int(re.search(r"UNIT_BUILD\s*=\s*(\d+)", portal).group(1))

# unit.html: stil unit, LAT (x=8), API pe aceeasi adresa (B='')
s = (ROOT / "unit.html").read_text(encoding="utf-8").replace("\r\n", "\n")
s = re.sub(r"var B='[^']*';", "var B='';", s)
s = re.sub(r"var PB=\d+;", "var PB=%d;" % unit_build, s)
for k, v in (("TOPP", 62), ("LEFTP", 56), ("BOTP", 16), ("RIGHTP", 10)):
    s = re.sub(r"var %s=\d+;" % k, "var %s=%d;" % (k, v), s)
for a, b in re.findall(r'\{"((?:[^"\\]|\\.)*)", "((?:[^"\\]|\\.)*)"\}', (SRC / "WideLayout.java").read_text(encoding="utf-8")):
    a, b = a.replace('\\"', '"'), b.replace('\\"', '"')
    s = s.replace(a, b)
s = re.sub(r"var LEFTP=\d+;", "var LEFTP=8;", s).replace("var WIDE=0;", "var WIDE=1;")
(MAIN / "our.html").write_text(s, encoding="utf-8", newline="\n")
print("our.html", len(s.encode("utf-8")), "octeti")

shutil.copyfile(ROOT / "smeg_probe/bridge/src/main/assets/portal/diag.html", MAIN / "diag.html")
print("diag.html", (MAIN / "diag.html").stat().st_size, "octeti")

(MAIN / "page_build.h").write_text(
    "#pragma once\n"
    "#define UNIT_PAGE_BUILD %d\n" % unit_build, encoding="utf-8", newline="\n")
print("page_build.h unit=%d" % unit_build)
