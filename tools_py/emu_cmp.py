import sys, os, struct, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from emu_det import *
from map020_rebuild import decode_block
exe, folder, gendet, supf = sys.argv[1:5]
r = DetRunner(exe, folder, gendet)
gen = open(gendet, 'rb').read()
c = collections.Counter(); bad = 0
for sup in [int(x, 0) for x in open(supf).read().split()]:
    for b0 in range(256):
        o = r.offset(sup, b0)
        if not o: continue
        h = r.drs[o-1:o+9]; sh = struct.unpack('>H', h[:2])[0]; f1, f2 = struct.unpack('>HH', h[4:8])
        raw = r.drs[o-1:o-1+sh+f1+f2]
        segs, table, f3, hd = decode_block(raw, gen)
        rv, n, rec, msgs, log = r.run(o)
        c['blocks'] += 1
        ne = sum(1 + len(x['shape']) for x in segs)
        if rv != 3 or n != ne: c['count_mismatch'] += 1; continue
        mem = r.e.rd(rec, n * 0x23)
        # blocul poate avea mai multe recorduri mem decat segmente (shape words extra) -> ne uitam doar la primele n necompuse
        i = 0
        for sg in segs:
            m = mem[i*0x23:(i+1)*0x23]; i += 1 + len(sg['shape'])
            a3 = (m[1] >> 4) | ((m[0] & 0x3f) << 4); a2 = (m[2] >> 2) | ((m[1] & 0xf) << 6); a1 = m[3] | ((m[2] & 3) << 8); a4 = m[0xf] | ((m[0xe] & 3) << 8)
            c['segs'] += 1
            c['coords_ok'] += sorted((a1, a2, a3, a4)) == sorted((sg['x0'], sg['y0'], sg['xe'], sg['ye']))
            c['coords_exact'] += (a3, a2, a1, a4) == (sg['x0'], sg['y0'], sg['xe'], sg['ye'])
            cls = m[0xb] | ((m[10] & 0xf) << 8); c['class_ok'] += cls == sg['code']
print(dict(c))
