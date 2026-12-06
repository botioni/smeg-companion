import sys, struct, zlib

path, out_png = sys.argv[1], sys.argv[2]
W = H = 1400
data = open(path, "rb").read()
REC = 23
pix = bytearray([255]) * (W * H)

def line(x0, y0, x1, y1):
    dx, dy = abs(x1 - x0), -abs(y1 - y0)
    sx = 1 if x0 < x1 else -1
    sy = 1 if y0 < y1 else -1
    err = dx + dy
    while True:
        if 0 <= x0 < W and 0 <= y0 < H:
            pix[y0 * W + x0] = 0
        if x0 == x1 and y0 == y1:
            break
        e2 = 2 * err
        if e2 >= dy:
            err += dy; x0 += sx
        if e2 <= dx:
            err += dx; y0 += sy

CX,CY,R=7925,152906,40000
S=(W-1)/(2*R)
for i in range(len(data) // REC):
    b = data[i * REC:i * REC + 16]
    x1, y1, x2, y2 = struct.unpack(">IIII", b)
    line(int((x1-CX+R)*S), H-1-int((y1-CY+R)*S), int((x2-CX+R)*S), H-1-int((y2-CY+R)*S))

raw = b"".join(b"\x00" + bytes(pix[y * W:(y + 1) * W]) for y in range(H))
def chunk(t, d):
    c = struct.pack(">I", len(d)) + t + d
    return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 0, 0, 0, 0)) + \
      chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
open(out_png, "wb").write(png)
print("ok")
