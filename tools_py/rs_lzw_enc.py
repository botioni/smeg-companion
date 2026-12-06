"""Codificator RS-LZW (inversul lui rs_lzw.py). Pastreaza regulile decodorului:
coduri MSB-first, latime 9 -> 10 biti, primul cod liber 258, 256=reset, 257=EOD,
bloc se termina cand nxt>=1024: aliniere la octet + 16 biti salt (gap) intre blocuri."""
import struct
def rs_compress(data, head2_6=b'\x0e\x01\x00\x00', gap=b'\x00\x00'):
    out = bytearray(); acc = 0; nb = 0
    def put(code, w):
        nonlocal acc, nb
        acc = (acc << w) | code; nb += w
        while nb >= 8:
            out.append((acc >> (nb-8)) & 255); nb -= 8
        acc &= (1 << nb) - 1
    def align():
        nonlocal acc, nb
        if nb: out.append((acc << (8-nb)) & 255); acc = 0; nb = 0
    n = len(data); i = 0; first = True
    starts = []; ends = []
    while i < n:
        if not first:
            align(); out.extend(gap)
        first = False
        starts.append(14 + len(out))
        table = {bytes([k]): k for k in range(256)}
        nxt = 258; width = 9; prev_len = None
        count = 0
        while i < n:
            # cel mai lung sir din tabel
            j = i + 1
            cur = data[i:j]
            while j < n and data[i:j+1] in table: j += 1
            cur = data[i:j]
            code = table[cur]
            put(code, width)
            i = j
            # decodorul adauga intrarea la citirea codului URMATOR (prev+primul octet al lui cur)
            if prev_len is not None:
                table[prev_str + cur[:1]] = nxt  # intrare adaugata de decodor la acest pas
                nxt += 1
            prev_str = cur; prev_len = len(cur)
            if nxt >= (1 << width) and width < 10: width += 1
            if nxt >= 1024: break
        ends.append(i)
    put(257, width); align()
    body = bytes(out)
    ng = (len(starts) + 9) // 10
    idx = b''
    for g in range(ng):
        a = starts[g*10]
        e = ends[min(g*10+9, len(ends)-1)]
        if g == ng-1: e = n - 1
        idx += struct.pack('<II', a, e)
    f = 14 + len(body)
    return b'RS' + struct.pack('<III', ng, f, n) + body + idx
