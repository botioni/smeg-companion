"""main/our.html = unit.html (schelete), lat, cu API pe aceeasi adresa (B=''). Ruleaza dupa ce schimbi unit.html."""
import re
from pathlib import Path
ROOT = Path(__file__).resolve().parent.parent
s = (ROOT / "unit.html").read_text(encoding="utf-8").replace("\r\n", "\n")
src = ROOT / "smeg_probe/bridge/src/main/java/ro/smegbridge"
pb = re.search(r"UNIT_BUILD\s*=\s*(\d+)", (src / "PortalServer.java").read_text(encoding="utf-8")).group(1)
s = re.sub(r"var B='[^']*';", "var B='';", s)
s = re.sub(r"var PB=\d+;", "var PB=%s;" % pb, s)
for k, v in (("TOPP", 62), ("LEFTP", 56), ("BOTP", 16), ("RIGHTP", 10)):
    s = re.sub(r"var %s=\d+;" % k, "var %s=%d;" % (k, v), s)
for a, b in re.findall(r'\{"((?:[^"\\]|\\.)*)", "((?:[^"\\]|\\.)*)"\}', (src / "WideLayout.java").read_text(encoding="utf-8")):
    a, b = a.replace('\\"', '"'), b.replace('\\"', '"')
    s = s.replace(a, b)
s = re.sub(r"var LEFTP=\d+;", "var LEFTP=8;", s).replace("var WIDE=0;", "var WIDE=1;")
(Path(__file__).resolve().parent / "main/our.html").write_text(s, encoding="utf-8", newline="\n")
print("our.html", len(s.encode("utf-8")), "octeti")
