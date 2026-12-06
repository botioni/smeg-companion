"""Repachetare 020.BIN (gzip(tar)) cu fisiere inlocuite, la DIMENSIUNE IDENTICA cu originalul.
python map020_pack.py <020.BIN original> <out 020.BIN> [member=fisier ...]
ex: 020/020POI.DAT=C:/x/020POI.DAT
Pastreaza ordinea, antetele (nume/mod/mtime/uid/gid) si formatul GNU din tar-ul original.
Fisierul gzip rezultat are exact dimensiunea originalului (umplutura in FCOMMENT), deoarece
DESCRI.DAT (manifest upgrade) contine size=368238750 pentru 020.BIN, iar checksum-ul .inf nu e recalculabil.
"""
import sys, gzip, tarfile, io, copy, zlib, struct, os

def pack(src, dst, repl, target_size=None):
    raw = gzip.open(src, 'rb').read()
    t = tarfile.open(fileobj=io.BytesIO(raw))
    out = io.BytesIO()
    w = tarfile.open(fileobj=out, mode='w', format=tarfile.GNU_FORMAT)
    for m in t.getmembers():
        mi = copy.copy(m)
        if m.isfile():
            data = open(repl[m.name], 'rb').read() if m.name in repl else t.extractfile(m).read()
            mi.size = len(data)
            w.addfile(mi, io.BytesIO(data))
        else:
            w.addfile(mi)
    w.close()
    tar = out.getvalue()
    hdr = open(src, 'rb').read(10)
    mtime = struct.unpack('<I', hdr[4:8])[0]
    target = target_size if target_size is not None else os.path.getsize(src)
    c = zlib.compressobj(9, zlib.DEFLATED, -15)
    defl = c.compress(tar) + c.flush()
    trailer = struct.pack('<II', zlib.crc32(tar) & 0xffffffff, len(tar) & 0xffffffff)
    head_base = b'\x1f\x8b\x08\x08' + struct.pack('<I', mtime) + b'\x00\x0b' + b'020.tar\x00'
    base = len(head_base) + len(defl) + len(trailer)
    if target == 0:
        pad = 0
        gz = head_base + defl + trailer
    else:
        pad = target - base
        if pad == 0:
            gz = head_base + defl + trailer
        elif pad >= 2:
            h = bytearray(head_base); h[3] = 0x18   # FNAME + FCOMMENT
            gz = bytes(h) + b' ' * (pad - 1) + b'\x00' + defl + trailer
        else:
            raise SystemExit('arhiva noua e prea mare pentru dimensiunea tinta: pad=%d' % pad)
    open(dst, 'wb').write(gz)
    return raw, tar

if __name__ == '__main__':
    repl = dict(a.split('=', 1) for a in sys.argv[3:])
    raw, tar = pack(sys.argv[1], sys.argv[2], repl)
    print('tar identic cu originalul:', raw == tar, len(raw), len(tar))
