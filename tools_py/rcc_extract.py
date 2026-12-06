"""Extractor pentru fisiere Qt .rcc (binar). Folosire: python rcc_extract.py in.rcc out_dir"""
import struct, sys, os, zlib

def main(path, out):
    d = open(path, 'rb').read()
    assert d[:4] == b'qres', 'nu e rcc'
    ver, toff, doff, noff = struct.unpack('>IIII', d[4:20])
    esz = 22 if ver >= 2 else 14
    print('version', ver, 'size', len(d))

    def name(off):
        n = struct.unpack('>H', d[noff + off:noff + off + 2])[0]
        return d[noff + off + 6:noff + off + 6 + n * 2].decode('utf-16-be')

    def entry(i):
        o = toff + i * esz
        no, fl = struct.unpack('>IH', d[o:o + 6])
        if fl & 2:
            cnt, first = struct.unpack('>II', d[o + 6:o + 14])
            return no, fl, cnt, first
        _c, _l, dof = struct.unpack('>HHI', d[o + 6:o + 14])
        return no, fl, dof, None

    count = [0]
    def walk(i, base):
        no, fl, a, b = entry(i)
        nm = name(no) if i else ''
        p = os.path.join(base, nm)
        if fl & 2:
            os.makedirs(p, exist_ok=True)
            for k in range(a):
                walk(b + k, p)
        else:
            o = doff + a
            n = struct.unpack('>I', d[o:o + 4])[0]
            data = d[o + 4:o + 4 + n]
            if fl & 1:
                data = zlib.decompress(data[4:])
            os.makedirs(base, exist_ok=True)
            open(p, 'wb').write(data)
            count[0] += 1
    walk(0, out)
    print('extrase', count[0], 'fisiere ->', out)

main(sys.argv[1], sys.argv[2])
