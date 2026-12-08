"""Simuleaza Bridge pe PC: serveste paginile din asseturile Bridge + API fals (doar teste)."""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, parse_qs

ASSETS = Path(r"C:\Users\user\smeg\smeg_probe\bridge\src\main\assets\portal")
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8091
ICON = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
ITEMS = [
    {"app": a, "pkg": k, "color": c, "title": t, "time": tm, "text": x,
     "lines": x + chr(10) + chr(10).join("Rand %d din mesaj." % n for n in range(2, 9))}
    for (a, k, c, t, tm, x) in [
        ("WhatsApp", "com.whatsapp", "#00a884", "Nico", "12:41", "Salut, ajungi la masa?"),
        ("Telegram", "org.telegram.messenger", "#2aabee", "Birou", "12:38", "Raport gata"),
        ("Mesaje", "com.google.android.apps.messaging", "#34a853", "Banca", "11:40", "Cod: 4821"),
        ("WhatsApp", "com.whatsapp", "#00a884", "Mama", "11:12", "Sunt acasa, vii pe la noi?"),
        ("Gmail", "com.google.android.gm", "#ea4335", "Factura", "10:55", "Factura luna aceasta"),
        ("Telegram", "org.telegram.messenger", "#2aabee", "Grup", "10:20", "Intalnire la 15:00"),
        ("WhatsApp", "com.whatsapp", "#00a884", "Andrei", "09:48", "Ti-am trimis pozele"),
        ("Mesaje", "com.google.android.apps.messaging", "#34a853", "Curier", "09:05", "Coletul ajunge azi"),
        ("Gmail", "com.google.android.gm", "#ea4335", "Oferta", "08:30", "Reducere 20%"),
    ]
]


for i, it in enumerate(ITEMS):
    it["id"] = 100 - i
START = __import__("time").time()


def cur():
    k = int((__import__("time").time() - START) // 40)
    extra = [{"app": "WhatsApp", "pkg": "com.whatsapp", "color": "#00a884", "title": "Nou %d" % n, "time": "13:%02d" % n,
              "text": "Mesaj nou numarul %d" % n, "lines": "Mesaj nou numarul %d" % n, "id": 200 + n} for n in range(k, 0, -1)]
    return (extra + ITEMS)[:20]


def brief(it, full=False):
    d = {x: it[x] for x in ("id", "app", "pkg", "color", "title", "time", "text")}
    if full:
        d["lines"] = it["lines"]
    return d


class H(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body, ctype="application/json; charset=utf-8"):
        b = body.encode("utf-8") if isinstance(body, str) else body
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(b)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        u = urlparse(self.path)
        p = u.path
        q = parse_qs(u.query)
        if p in ("/dashboard.html", "/", "/index.html"):
            self.send(200, (ASSETS / "dashboard.html").read_text(encoding="utf-8"), "text/html; charset=utf-8")
        elif p in ("/before.html", "/after.html"):
            self.send(200, (Path(__file__).parent / ("_" + p[1:])).read_text(encoding="utf-8"), "text/html; charset=utf-8")
        elif p == "/unit.html":
            self.send(200, (ASSETS / "unit.html").read_text(encoding="utf-8"), "text/html; charset=utf-8")
        elif p == "/api/notifications" and q.get("c") == ["1"]:
            L = cur(); last = int(q.get("l", ["-1"])[0])
            d = {"enabled": True, "battery": 78, "signal": 3, "v": 1, "count": len(L), "ls": L[0]["id"], "cmd": []}
            if last >= 0 and L[0]["id"] > last:
                d["nw"] = brief(L[0])
            self.send(200, json.dumps(d))
        elif p == "/api/notifs":
            L = cur(); o = int(q.get("o", ["0"])[0]); n = int(q.get("n", ["5"])[0])
            self.send(200, json.dumps({"tot": len(L), "off": o, "items": [brief(x) for x in L[o:o + n]]}))
        elif p == "/api/notif":
            i = int(q.get("id", ["-1"])[0])
            r = [x for x in cur() if x["id"] == i]
            self.send(200, json.dumps(brief(r[0], True) if r else {"gone": 1}))
        elif p == "/api/notifications":
            self.send(200, json.dumps({"enabled": True, "battery": 78, "signal": 3, "v": "1", "items": ITEMS}))
        elif p == "/api/status":
            self.send(200, json.dumps({"battery": 78, "signal": 3}))
        elif p == "/api/commands":
            self.send(200, "[]")
        elif p == "/api/nmea":
            self.send(200, json.dumps({"fix": True, "lat": 46.7712, "lon": 23.5897, "alt": 355}))
        elif p == "/api/place":
            self.send(200, json.dumps({"ok": True, "text": "Strada Republicii, Cluj-Napoca"}))
        elif p == "/api/pageinfo":
            self.send(200, json.dumps({"build": 1 if q.get("p") == ["unit"] else 88,
                                       "url": "/unit.html" if q.get("p") == ["unit"] else "/dashboard.html"}))
        elif p == "/api/icon64":
            self.send(200, ICON, "text/plain")
        elif p in ("/api/viewport", "/api/report", "/api/ack"):
            self.send(200, '{"ok":true}')
        else:
            self.send(404, "not found", "text/plain")


ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
