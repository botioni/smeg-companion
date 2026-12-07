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
    {"app": "WhatsApp", "pkg": "com.whatsapp", "color": "#00a884", "title": "Nico", "time": "12:41", "text": "Salut, ajungi la masa?"},
    {"app": "Telegram", "pkg": "org.telegram.messenger", "color": "#2aabee", "title": "Birou", "time": "12:38", "text": "Raport gata"},
    {"app": "Mesaje", "pkg": "com.google.android.apps.messaging", "color": "#34a853", "title": "Banca", "time": "11:40", "text": "Cod: 4821"},
]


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
        elif p == "/unit.html":
            self.send(200, (ASSETS / "unit.html").read_text(encoding="utf-8"), "text/html; charset=utf-8")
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
