"""Genereaza numere civice (INSCIV/*.S_C) din adresele OSM si le adauga in fisierele pe zona.

- blocurile vechi ale parcelelor ale caror DRS a fost regenerat sunt ELIMINATE (idx-urile nu mai sunt valide)
- adresele se leaga de segmentele DRS noi dupa numele strazii (normalizat) + cea mai mica distanta
- NUM_CIV: a=primul numar (u24 LE), flag: 0x00=pare, 0x40=impare, 0x80=consecutive, 0x20=delta negativ,
  delta = ((flag&0x1f)<<8)|low; latura goala = a=0,flag=0,delta=0.
python map020_addr.py <folder orig> <folder patch> <gen> <addr.pkl> <ways.pkl> <classmap.json> <out>
"""
import sys, os, struct, pickle, json, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rs_lzw_fast import rs_fast
from rs_lzw_enc import rs_compress
from map020_sc import parse_file, serialize
from map020_gen import gen_blocks
from map020_geo import ll_to_xy
from map020_names import ascii_up, strip_type
from map020_rebuild import decode_block

def u16(b, o): return struct.unpack('>H', b[o:o+2])[0]
def u32(b, o): return struct.unpack('>I', b[o:o+4])[0]

class TopNames:
    def __init__(s, roots):
        s.roots = roots; s.nm = {}; s.top = {}
    def _load(s, rel):
        for r in s.roots:
            try: return rs_fast(open(r + '/' + rel, 'rb').read())[0]
            except OSError: pass
        return None
    def name(s, adm, idx):
        fo = '%d_%02d' % (adm[0], adm[1]); t = adm[2]
        if fo not in s.nm: s.nm[fo] = s._load('%s/TOP/NAMETOP.LZW' % fo)
        if s.nm[fo] is None: return None
        if (fo, t) not in s.top: s.top[(fo, t)] = s._load('%s/TOP/LZW%03d.TOP' % (fo, t))
        top = s.top[(fo, t)]
        if not top or idx < 0 or (idx+1)*21 > len(top): return None
        r = top[idx*21:idx*21+21]; p = int.from_bytes(r[5:8], 'little')
        if p < 1 or p > len(s.nm[fo]): return None
        e = s.nm[fo].find(b'\0', p-1)
        try: return s.nm[fo][p-1:e].decode('utf8', 'replace')
        except Exception: return None

def parse_num(s):
    d = ''
    for ch in s.strip():
        if ch.isdigit(): d += ch
        elif d: break
    return int(d) if d else None

def num_field(nums):
    if not nums: return b'\0'*5
    a = min(nums); b = max(nums)
    if b - a > 8191: b = a + 8191
    delta = b - a
    if delta == 0 or delta % 2 == 0:
        flag = 0x40 if (a & 1) else 0x00          # toate impare / toate pare
    else:
        flag = 0x80                                # consecutive
    return bytes([a & 0xff, (a >> 8) & 0xff, (a >> 16) & 0xff, flag | ((delta >> 8) & 0x1f), delta & 0xff])

def main(orig, patched, gendet, addr_pkl, ways_pkl, cm_file, out, parcels_file=None):
    if parcels_file:
        newpids = set()
        for line in open(parcels_file):
            a = line.split()
            if len(a) == 3: newpids.add((int(a[0]), int(a[1]), int(a[2])))
        print('parcele generate (din lista)', len(newpids), flush=True)
    else:
        ways = pickle.load(open(ways_pkl, 'rb')); cm = json.load(open(cm_file))
        print('gen_blocks...', flush=True)
        newp = gen_blocks(ways, cm); newpids = set(newp.keys()); del newp
        print('parcele generate', len(newpids), flush=True)
    dpa = rs_fast(open(patched + '/020DPA.LZW', 'rb').read())[0]
    dps = open(patched + '/020_EX.DPS', 'rb').read()
    page = [u16(dps, s*20+18) for s in range(len(dps)//20)]
    gen = open(gendet, 'rb').read()
    TN = TopNames([patched, orig])
    addrs = pickle.load(open(addr_pkl, 'rb'))
    print('adrese', len(addrs), flush=True)
    bypar = collections.defaultdict(list); stat = collections.Counter()
    for a in addrs:
        n = parse_num(a['num'])
        if n is None or not a['street']: stat['fara numar/strada'] += 1; continue
        x, y = ll_to_xy(a['lat'], a['lon'])
        col, row = int(x//1000), int(y//1000)
        b0 = ((row & 15) << 4) | (col & 15); b1 = (((row >> 4) & 15) << 4) | ((col >> 4) & 15)
        macro = (col // 256) + (row // 256) * 28
        pid = (b0, b1, macro)
        if pid not in newpids: stat['parcela neregenerata'] += 1; continue
        bypar[pid].append((n, a['street'], x-col*1000, y-row*1000))
    print('adrese in parcele noi', sum(len(v) for v in bypar.values()), 'parcele', len(bypar), flush=True)
    outblocks = collections.defaultdict(list)
    fdr = open(patched + '/020_DET.DRS', 'rb')
    for pid, items in bypar.items():
        b0, b1, macro = pid; sup = macro*256+b1
        if sup >= len(page): stat['no page'] += len(items); continue
        pg = page[sup]
        if pg == 0xffff: stat['ffff page'] += len(items); continue
        j = pg*256+b0
        if j*16+16 > len(dpa): stat['oob'] += len(items); continue
        off = u32(dpa, j*16)
        if not off: stat['no drs'] += len(items); continue
        fdr.seek(off-1); h = fdr.read(10); sh, cnt, f1, f2, f3 = struct.unpack('>5H', h)
        raw = h + fdr.read(sh-10+f1+f2)
        try: segs, table, _, _ = decode_block(raw, gen)
        except Exception: stat['decode fail'] += len(items); continue
        nad = table[0] if table else 0
        adm = table[1:1+7*nad] if nad else b''
        p = 1+7*nad
        na = u16(table, p) if table else 0
        a = [u16(table, p+2+2*i) for i in range(na)]
        names = []
        for sg in segs:
            nm = ''; r8 = sg.get('name', 0)
            if r8 and 0 < r8 <= len(a):
                t = TN.name(adm, a[r8-1])
                if t: nm = ascii_up(strip_type(t))
            names.append(nm)
        eidx = []; c = 0
        for sg in segs: eidx.append(c); c += 1 + len(sg['shape'])
        segpts = []
        for sg in segs: segpts.append([(sg['x0'], sg['y0'])] + list(sg['shape']) + [(sg['xe'], sg['ye'])])
        segnums = collections.defaultdict(lambda: [[], []]); segpos = {}
        for n, st, lx, ly in items:
            sn = ascii_up(strip_type(st))
            best = None; bd = 1e18
            for si, pts in enumerate(segpts):
                if names[si] != sn: continue
                for q in range(len(pts)-1):
                    ax, ay = pts[q]; bx, by = pts[q+1]
                    dx, dy = bx-ax, by-ay; L = dx*dx+dy*dy
                    t = 0 if L == 0 else max(0, min(1, ((lx-ax)*dx+(ly-ay)*dy)/L))
                    px, py = ax+t*dx, ay+t*dy
                    d = (lx-px)**2 + (ly-py)**2
                    if d < bd:
                        bd = d; cross = dx*(ly-ay)-dy*(lx-ax)
                        best = (si, px, py, 1 if cross >= 0 else 0)
            if best is None or bd > 3600:
                # fallback: cel mai apropiat segment (numele poate differi putin)
                best = None; bd = 1e18
                for si, pts in enumerate(segpts):
                    for q in range(len(pts)-1):
                        ax, ay = pts[q]; bx, by = pts[q+1]
                        dx, dy = bx-ax, by-ay; L = dx*dx+dy*dy
                        t = 0 if L == 0 else max(0, min(1, ((lx-ax)*dx+(ly-ay)*dy)/L))
                        px, py = ax+t*dx, ay+t*dy
                        d = (lx-px)**2 + (ly-py)**2
                        if d < bd:
                            bd = d; cross = dx*(ly-ay)-dy*(lx-ax)
                            best = (si, px, py, 1 if cross >= 0 else 0)
                if best is None or bd > 900:
                    stat['fara segment'] += 1; continue
                stat['fallback'] += 1
            si, px, py, side = best
            segnums[eidx[si]][side].append(n)
            segpos.setdefault(eidx[si], (px, py))
            stat['ok'] += 1
        if not segnums: continue
        zone = adm[2] if len(adm) >= 3 else None
        if zone is None: stat['fara zona'] += len(items); continue
        fo = '%d_%02d' % (adm[0], adm[1])
        pidb = bytes([b0, b1, (macro >> 8) & 0xff, macro & 0xff])
        for idx in segnums:
            nm = num_field(sorted(set(segnums[idx][0]))) + num_field(sorted(set(segnums[idx][1])))
            px, py = segpos[idx]; px = int(round(px)); py = int(round(py))
            pos = ((px & 0x3ff) << 14) | ((py & 0x3ff) << 4)
            v = (idx & 0x3fff) | 0x4000 | 0x8000
            blk = b'\0\0\0\0' + pidb + pos.to_bytes(3, 'big') + pidb + struct.pack('>H', v) + nm
            outblocks[(fo, zone)].append(((macro, b1, b0, pos), blk))
    fdr.close()
    print('stat', dict(stat), 'zone', len(outblocks), flush=True)
    os.makedirs(out, exist_ok=True)
    for (fo, zone), lst in sorted(outblocks.items()):
        lst.sort(key=lambda x: x[0]); blks = [b for _, b in lst]
        fn = '%s/%s/INSCIV/LZW%03d.S_C' % (orig, fo, zone)
        try: d = rs_fast(open(fn, 'rb').read())[0]
        except OSError: d = b''
        old = parse_file(d)[0] if d else []
        keep = []
        for pre, pid, pos, groups in old:
            touched = any((g[0][0], g[0][1], g[0][2] << 8 | g[0][3]) in newpids for g in groups)
            if touched: continue
            keep.append((pre, pid, pos, groups))
        nd = serialize(keep) + b''.join(blks)
        dst = '%s/%s/INSCIV' % (out, fo); os.makedirs(dst, exist_ok=True)
        open('%s/LZW%03d.S_C' % (dst, zone), 'wb').write(rs_compress(nd))
        print('  %s/%03d: vechi %d pastrate %d noi %d | %d -> %d B' % (fo, zone, len(old), len(keep), len(blks), len(d), len(nd)), flush=True)
    print('gata', flush=True)

if __name__ == '__main__':
    main(*sys.argv[1:8])
