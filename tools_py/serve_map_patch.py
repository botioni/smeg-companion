"""Serveste fisierele din out/reg020_v12 in reteaua locala (HTTP), ca Bridge sa le descarce.

Rulare:  python tools_py\\serve_map_patch.py [port]
Apoi in Bridge -> Harta 020 pui URL-ul afisat (ex: http://192.168.1.50:8000/MAPFILES_020_v12.zip).
"""
import http.server
import os
import socket
import sys

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    'out', 'reg020_v12')


def local_ips():
    ips = []
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(('8.8.8.8', 80))
        ips.append(s.getsockname()[0])
        s.close()
    except Exception:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip not in ips and not ip.startswith('127.'):
                ips.append(ip)
    except Exception:
        pass
    return ips


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8000
    os.chdir(ROOT)
    httpd = http.server.ThreadingHTTPServer(('0.0.0.0', port),
                                            http.server.SimpleHTTPRequestHandler)
    print('Director:', ROOT, flush=True)
    for ip in local_ips():
        print(f'PATCH : http://{ip}:{port}/MAPFILES_020_v12.zip', flush=True)
        print(f'UPDATE: http://{ip}:{port}/SMEG_020_UPDATE_Toata_regiunea_020.zip', flush=True)
    print('Ctrl+C pentru oprire.', flush=True)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == '__main__':
    main()
