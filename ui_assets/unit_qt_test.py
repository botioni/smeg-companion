"""Test pagina Unit cu fontul REAL al unitatii (GillSansPSA.ttf) si fara proprietatile CSS
nesuportate de QtWebKit 4.5 (background-size / border-radius fara prefix). Foloseste playwright.
Rulare: <python cu playwright> ui_assets/unit_qt_test.py [url] [out.png]"""
import base64, re, sys
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
FONT = ROOT / "analysis_out/media_nav/Data_base/TMP/lib/fonts/GillSansPSA.ttf"
URL = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8091/unit.html"
OUT = sys.argv[2] if len(sys.argv) > 2 else str(ROOT / "ui_assets/_qt_test.png")
b64 = base64.b64encode(FONT.read_bytes()).decode()
# doar varianta normala: bold-ul se sintetizeaza (ca pe unitate)
FACE = "@font-face{font-family:'Gill Sans PSA';src:url(data:font/ttf;base64,%s)}" % b64
SPTOP = sys.argv[3] if len(sys.argv) > 3 else None


def old_webkit(html):
    # QtWebKit 4.5: nu cunoaste proprietatile fara prefix
    html = re.sub(r"(?<![-\w])background-size\s*:[^;}\"]*;?", "", html)
    html = re.sub(r"(?<![-\w])border-radius\s*:[^;}\"]*;?", "", html)
    if SPTOP:
        html = html.replace('<div id="sp" style="top:53px">', '<div id="sp" style="top:%spx">' % SPTOP)
    return html.replace("</head>", "<style>" + FACE + "</style></head>", 1)


with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 800, "height": 480})
    def handler(route):
        r = route.fetch()
        ct = r.headers.get("content-type", "")
        if "text/html" in ct:
            route.fulfill(response=r, body=old_webkit(r.text()))
        else:
            route.fulfill(response=r)
    pg.route("**/*", handler)
    pg.goto(URL)
    pg.wait_for_timeout(2500)
    if len(sys.argv) > 4:
        pg.evaluate(sys.argv[4]); pg.wait_for_timeout(300)
    pg.screenshot(path=OUT)
    b.close()
print("ok", OUT)
