import sys, struct

def rs_decompress(d):
    assert d[:2] == b"RS"
    unc = struct.unpack("<I", d[10:14])[0]
    buf = d[14:]
    nbits = len(buf) * 8
    bitpos = 0
    out = bytearray()
    blocks = 0
    def read(w):
        nonlocal bitpos
        if bitpos + w > nbits:
            return None
        v = 0
        for _ in range(w):
            v = (v << 1) | ((buf[bitpos >> 3] >> (7 - (bitpos & 7))) & 1)
            bitpos += 1
        return v
    while len(out) < unc:
        table = {i: bytes([i]) for i in range(256)}
        nxt, width, prev = 258, 9, None
        blocks += 1
        if blocks > 1:
            bitpos += 16
        while True:
            c = read(width)
            if c is None:
                return bytes(out), unc, blocks, "eof"
            if c == 256:
                if prev is None:
                    continue
                table = {i: bytes([i]) for i in range(256)}
                nxt, width, prev = 258, 9, None
                continue
            if c == 257:
                return bytes(out), unc, blocks, "eod"
            if c in table:
                e = table[c]
            elif c == nxt and prev is not None:
                e = prev + prev[:1]
            else:
                return bytes(out), unc, blocks, "bad %d at out=%d nxt=%d w=%d" % (c, len(out), nxt, width)
            out += e
            if prev is not None:
                table[nxt] = prev + e[:1]
                nxt += 1
            prev = e
            if nxt >= (1 << width) and width < 10:
                width += 1
            if nxt >= 1024:
                bitpos = (bitpos + 7) & ~7
                break
    return bytes(out), unc, blocks, "done"

if __name__ == "__main__":
    d = open(sys.argv[1], "rb").read()
    out, unc, blocks, st = rs_decompress(d)
    print("out=%d expected=%d blocks=%d status=%s" % (len(out), unc, blocks, st))
    if len(sys.argv) > 2:
        open(sys.argv[2], "wb").write(out)
