"""Constructie DSS (020_EX.DSS, 51 B/record) din reteaua DRS - metoda ORACOL (validata pe harta originala, vezi FORMAT_NOTES §48).
Reguli decodate:
  - retea "majora" = segmente cu (GENDET>>11)&7 < 3
  - noduri DSS = noduri de margine de super (x sau y in {0,16000}) + jonctiuni cu >=3 segmente majore
  - legatura DSS = lant de segmente majore intre doua noduri DSS (prin noduri de grad 2)
  - @0..3 nod A, @4..7 nod B (steag nibble sus: 1 y=0, 2 y=16000, 4 x=16000, 8 x=0)
  - @12 = b0 (celula parcela in super) a primului segment DRS la A, @13..15 = (elem B: 12 biti)<<12 | (elem A: 12 biti), @18 = b0 la B
    (elem = primul element al segmentului daca porneste in nod, ultimul daca se termina in nod)
  - @16..17 BE16 = nr elemente (segmente+cuvinte forma) | 0x2000 daca (g>>23)&1 al primului segment | 0x4000 (nedecodat, din sablon)
  - @25..28 inele (BE16 &0x3fff) ; @8 grade; @29..37,@41 = 0 ; costuri @38..40 (dir0), @42..44 (dir1)
Campuri nedecodate (@9..11, @19..24, @45..50) se iau dintr-un sablon per clasa (cel mai frecvent din original) sau 0."""
import struct, collections, math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rs_lzw_fast import rs_fast
from map020_geo import pid_to_colrow
from map020_rebuild import decode_block

def node_sum(r, o):
    b = r[o:o+4]
    return (b[3] | ((b[2] & 0x3f) << 8), (b[2] >> 6) | (b[1] << 2) | ((b[0] & 0xf) << 10))
def put_node_sum(r, o, x, y, flag):
    r[o] = ((flag & 15) << 4) | ((y >> 10) & 0xf); r[o+1] = (y >> 2) & 0xff
    r[o+2] = ((x >> 8) & 0x3f) | ((y & 3) << 6); r[o+3] = x & 0xff
def edge_flag(n): return (1 if n[1] == 0 else 0) | (2 if n[1] == 16000 else 0) | (4 if n[0] == 16000 else 0) | (8 if n[0] == 0 else 0)

class Reader:
    def __init__(s, folder, gendet):
        s.gen = open(gendet, 'rb').read()
        s.dps = open(folder + '/020_EX.DPS', 'rb').read()
        s.dpa = rs_fast(open(folder + '/020DPA.LZW', 'rb').read())[0]
        s.src = open(folder + '/020_DET.DRS', 'rb'); s.cache = {}
    def G(s, c): return struct.unpack('>I', s.gen[(c-1)*4:(c-1)*4+4])[0]
    def block(s, s_idx, b0):
        macro, b1 = divmod(s_idx, 256)
        pg = struct.unpack('>H', s.dps[s_idx*20+18:s_idx*20+20])[0]
        j = pg*256 + b0
        if j*16+4 > len(s.dpa): return None
        o = struct.unpack('>I', s.dpa[j*16:j*16+4])[0]
        if not o: return None
        s.src.seek(o-1); h = s.src.read(10); sh = struct.unpack('>H', h[:2])[0]; f1, f2 = struct.unpack('>HH', h[4:8])
        raw = h + s.src.read(sh-10+f1+f2)
        segs, table, f3, hd = decode_block(raw, s.gen)
        return segs
    def super_segs(s, s_idx):
        out = []
        for b0 in range(256):
            sg = s.block(s_idx, b0)
            if not sg: continue
            gx = (b0 & 15)*1000; gy = (b0 >> 4)*1000; e = 0
            for x in sg:
                n = 1 + len(x['shape'])
                g = s.G(x['code'])
                out.append(dict(A=(gx+x['x0'], gy+x['y0']), B=(gx+x['xe'], gy+x['ye']), code=x['code'], g=g, blk=b0, first=e, last=e+n-1,
                                shape=[(gx+p[0], gy+p[1]) for p in x['shape']], n=n))
                e += n
        return out

def seglen(x):
    P = [x['A']] + x['shape'] + [x['B']]
    return sum(math.hypot(P[i+1][0]-P[i][0], P[i+1][1]-P[i][1]) for i in range(len(P)-1))

def chains(segs):
    maj = [x for x in segs if ((x['g'] >> 11) & 7) < 3]
    adj = collections.defaultdict(list)
    for k, x in enumerate(maj): adj[x['A']].append(k); adj[x['B']].append(k)
    keep = {n for n, ks in adj.items() if len(ks) >= 3 or n[0] in (0, 16000) or n[1] in (0, 16000)}
    res = []; seen = set()
    for n in sorted(keep):
        for k in adj[n]:
            if k in seen: continue
            prev = n; cur = k; path = []; ok = False
            while True:
                x = maj[cur]; fwd = (x['A'] == prev); nxt = x['B'] if fwd else x['A']; path.append((x, fwd))
                if nxt in keep: ok = True; break
                ks = [q for q in adj[nxt] if q != cur]
                if not ks: break
                prev = nxt; cur = ks[0]
            if ok:
                for x, f in path: seen.add(id(x))
                # marcheaza capatul de plecare ca vazut
                seen.add(k)
                res.append((n, nxt, path))
    return res, maj

# ---------------- model de campuri (din original) ----------------
def fit_model(R, dss, starts, N, nsup=120, seed=1):
    """sabloane per clasa (cod DRS al primului segment) + cost/m per clasa; din legaturile potrivite pe harta originala"""
    import random
    import numpy as np
    random.seed(seed)
    sample = [(a, starts[i+1][0] if i+1 < len(starts) else N, s) for i, (a, s) in enumerate(starts)
              if 8 <= ((starts[i+1][0] if i+1 < len(starts) else N) - a) <= 150]
    random.shuffle(sample)
    by = collections.defaultdict(list); crow = []
    for a, b, s in sample[:nsup]:
        segs = R.super_segs(s); ch, maj = chains(segs); mine = {}
        for A, B, path in ch: mine.setdefault(frozenset((A, B)), []).append((A, B, path))
        for r in range(a, b):
            rec = dss[r*51:(r+1)*51]; A = node_sum(rec, 0); B = node_sum(rec, 4)
            L = mine.get(frozenset((A, B)))
            if not L: continue
            a2, b2, path = L[0]
            if a2 == B: path = [(x, not f) for x, f in reversed(path)]
            code = path[0][0]['code']
            by[code].append(bytes(rec))
            crow.append((rec, path))
    tmpl = {}
    for code, rs in by.items():
        t = bytearray(51)
        for o in (16, 19, 20, 21, 22, 23, 24, 45, 46, 47, 48, 49, 50):
            t[o] = collections.Counter(r[o] for r in rs).most_common(1)[0][0]
        tmpl[code] = bytes(t)
    codes = sorted({x['code'] for rec, p in crow for x, f in p}); ci = {c: i for i, c in enumerate(codes)}
    kcost = []
    for off in (38, 42):
        X = []; y = []
        for rec, p in crow:
            c = int.from_bytes(rec[off:off+3], 'big')
            if c == 0: continue
            v = np.zeros(len(codes))
            for x, f in p: v[ci[x['code']]] += seglen(x)
            X.append(v); y.append(c)
        k = np.linalg.lstsq(np.array(X), np.array(y, float), rcond=None)[0]
        kcost.append({int(c): float(max(k[i], 50.0)) for c, i in ci.items()})
    sc = collections.defaultdict(collections.Counter)
    for rec, path in crow:
        cs = {x['code'] for x, f in path}
        if len(cs) == 1: sc[path[0][0]['code']][(rec[19] << 4) | (rec[20] >> 4)] += 1
    sumcls = {int(c): int(cn.most_common(1)[0][0]) for c, cn in sc.items()}
    return dict(tmpl={int(k): v.hex() for k, v in tmpl.items()}, k0=kcost[0], k1=kcost[1], sumcls=sumcls)

def _traversable(path):
    ok0 = ok1 = True
    for x, f in path:
        d = (x['g'] >> 14) & 7
        if d == 1 and not f: ok0 = False
        if d == 2 and f: ok0 = False
        if d == 1 and f: ok1 = False
        if d == 2 and not f: ok1 = False
    return ok0, ok1

def build_super(segs, orig_recs, model, gid_base=0, with_meta=False):
    """segs: segmente DRS ale super-parcelei (noua retea); orig_recs: recordurile DSS originale ale aceleiasi super-parcele (liste de bytes) sau [].
    -> lista de 51 B. Legaturile care au corespondent in original (capete la <=80 m, aceeasi orientare) refolosesc campurile nedecodate si
    costurile originale (scalate cu lungimea); celelalte folosesc sablonul clasei."""
    ch, maj = chains(segs)
    tm = {int(k): bytes.fromhex(v) for k, v in model['tmpl'].items()}
    k0 = {int(k): v for k, v in model['k0'].items()}; k1 = {int(k): v for k, v in model['k1'].items()}
    dflt = next(iter(tm.values())) if tm else bytes(51)
    orig = []
    for r in orig_recs:
        orig.append((node_sum(r, 0), node_sum(r, 4), r))
    used = set(); out = []; metas = []; seen_pairs = set()
    for A, B, path in ch:
        key = (A, B, id(path[0][0]))
        # dedup: aceeasi legatura gasita din celalalt capat
        sig = frozenset([id(x) for x, f in path])
        if sig in seen_pairs: continue
        seen_pairs.add(sig)
        # potrivire cu original
        best = None; bd = 80.0
        for i, (oa, ob, orr) in enumerate(orig):
            if i in used: continue
            d1 = math.hypot(oa[0]-A[0], oa[1]-A[1]) + math.hypot(ob[0]-B[0], ob[1]-B[1])
            d2 = math.hypot(oa[0]-B[0], oa[1]-B[1]) + math.hypot(ob[0]-A[0], ob[1]-A[1])
            if d1 < bd: bd = d1; best = (i, False)
            if d2 < bd: bd = d2; best = (i, True)
        if best and best[1]:   # orientare inversa fata de original -> inversam legatura
            A, B = B, A; path = [(x, not f) for x, f in reversed(path)]
        elif not best and (A[1], A[0]) > (B[1], B[0]):   # fara corespondent: A = capatul cu (y,x) mai mic (90,6% in original)
            A, B = B, A; path = [(x, not f) for x, f in reversed(path)]
        code = path[0][0]['code']
        if best: used.add(best[0]); base = bytearray(orig[best[0]][2])
        else:
            base = bytearray(tm.get(code, dflt)); gid_base += 1
            dl = collections.defaultdict(float)
            for x, f in path: dl[x['code']] += seglen(x)
            scode = model.get('sumcls', {}).get(str(max(dl, key=dl.get)))
            if scode is None: scode = max(dl, key=dl.get)
            base[19] = (scode >> 4) & 255; base[20] = (base[20] & 0x0f) | ((scode & 15) << 4)
            base[9:12] = (gid_base & 0xffffff).to_bytes(3, 'big')
        L = sum(seglen(x) for x, f in path)
        x0, f0 = path[0]; xl, fl = path[-1]
        e0 = x0['first'] if f0 else x0['last']; e1 = xl['last'] if fl else xl['first']
        put_node_sum(base, 0, A[0], A[1], edge_flag(A)); put_node_sum(base, 4, B[0], B[1], edge_flag(B))
        base[12] = x0['blk']; base[18] = xl['blk']
        base[13] = (e1 >> 4) & 0xff; base[14] = ((e1 & 15) << 4) | ((e0 >> 8) & 15); base[15] = e0 & 255
        cnt = sum(x['n'] for x, f in path)
        fl16 = (base[16] & 0x40) << 8 | (((x0['g'] >> 23) & 1) << 13)
        struct.pack_into('>H', base, 16, fl16 | (cnt & 0x1fff))
        ok0, ok1 = _traversable(path)
        for off, ok, kk in ((38, ok0, k0), (42, ok1, k1)):
            if not ok: c = 0
            else:
                oc = int.from_bytes(base[off:off+3], 'big')
                if best and oc > 0:
                    oL = math.hypot(*(orig[best[0]][0][i]-orig[best[0]][1][i] for i in (0, 1))) or 1.0
                    c = int(oc * L / max(L, 1.0) if False else oc)   # costul original se pastreaza (aceeasi legatura)
                else:
                    c = int(sum(seglen(x) * kk.get(x['code'], 600.0) for x, f in path))
            base[off:off+3] = min(c, 0xffffff).to_bytes(3, 'big')
        # index restrictii (@20lo|@21): Turning_allowed(tip,param) permite virajul daca !(param & 1<<(tip-1)); tip 0xf = sens interzis.
        # Legaturile noi (si cele cu sens inconsecvent cu costul) primesc o intrare neutra (param 0), cu nibble 0xf doar pe sensul blocat.
        dt = model.get('divtab')
        if dt:
            fa = int.from_bytes(base[38:41], 'big') == 0; fb = int.from_bytes(base[42:45], 'big') == 0
            dv = ((base[20] & 15) << 8) | base[21]
            okidx = False
            if best and 0 < dv <= len(dt):
                e = bytes.fromhex(dt[dv - 1]); okidx = ((e[0] >> 4) == 15) == fa and ((e[0] & 15) == 15) == fb
            if not okidx:
                dv = {(0, 0): 554, (1, 0): 1672, (0, 1): 417, (1, 1): 1737}[(int(fa), int(fb))]
                base[20] = (base[20] & 0xf0) | (dv >> 8); base[21] = dv & 255
        for o in range(29, 38): base[o] = 0
        base[41] = 0
        out.append(base); metas.append(dict(L=L, member=rid_is_member(path), code=code))
    # inele @25..28 (BE16&0x3fff) + grade @8
    adj = collections.defaultdict(list)
    for i, r in enumerate(out): adj[node_sum(r, 0)].append(i); adj[node_sum(r, 4)].append(i)
    for i, r in enumerate(out):
        for o, po in ((0, 25), (4, 27)):
            ends = adj[node_sum(r, o)]; k = ends.index(i); nxt = ends[(k+1) % len(ends)]
            struct.pack_into('>H', r, po, (struct.unpack('>H', r[po:po+2])[0] & 0x4000) | (nxt & 0x3fff))   # 0x8000 = 'divieto multiplo' (lant MFT cu id-uri vechi) -> sters
        da = min(len(adj[node_sum(r, 0)]) - 1, 7); db = min(len(adj[node_sum(r, 4)]) - 1, 7)
        r[8] = (r[8] & 0x03) | (da << 2) | (db << 5)
    if with_meta: return [bytes(r) for r in out], metas
    return [bytes(r) for r in out]

# ---------------- RID (020_EX.RID, 50 B) derivat din DSS ----------------
# RID = subset al legaturilor DSS (100% capete identice) cu gdet(prim segment) < 2 (recall 100%, precizie 92,5%).
# Octeti copiati din DSS: RID[1]=DSS[3] (x A lo), [10]=DSS[7] (x B lo), [8]=c0 lo, BE16@7 = nib0<<12|c0, BE16@0x10 = nib1<<12|c1,
# [20]=DSS[17] (nr elemente lo), [25]=DSS[12], [26]=DSS[18], [27..30]=DSS[29..32], [32..33]=DSS[34..35], [36..38]=DSS[38..40] (cost dir0),
# [40..42]=DSS[42..44] (cost dir1), [43..44]=DSS[45..46], [46..47]=DSS[47..48], [48..49]=DSS[49..50]; BE16@0x15 = lungime m.
def rid_is_member(path):
    return ((path[0][0]['g'] >> 11) & 7) < 2

def rid_from_dss(d, meta, tmpl):
    r = bytearray(tmpl if tmpl else bytes(50))
    A = node_sum(d, 0); B = node_sum(d, 4)
    r[0] = (r[0] & 0xc0) | ((A[0] >> 8) & 0x3f); r[1] = A[0] & 255
    r[2] = (r[2] & 0xc0) | ((A[1] >> 8) & 0x3f); r[3] = A[1] & 255
    r[9] = (r[9] & 0xc0) | ((B[0] >> 8) & 0x3f); r[10] = B[0] & 255
    r[11] = (r[11] & 0xc0) | ((B[1] >> 8) & 0x3f); r[12] = B[1] & 255
    c0 = ((d[14] & 15) << 8) | d[15]; c1 = (d[13] << 4) | (d[14] >> 4)
    c0n = 15 if int.from_bytes(d[38:41], 'big') == 0 else (r[7] >> 4) if (r[7] >> 4) not in (0, 15) else 2
    c1n = 15 if int.from_bytes(d[42:45], 'big') == 0 else (r[16] >> 4) if (r[16] >> 4) not in (0, 15) else 2
    struct.pack_into('>H', r, 7, (c0n << 12) | c0); struct.pack_into('>H', r, 0x10, (c1n << 12) | c1)
    cnt = struct.unpack('>H', d[16:18])[0] & 0x1fff
    struct.pack_into('>H', r, 0x13, (struct.unpack('>H', bytes(r[0x13:0x15]))[0] & 0xc000) | cnt)
    struct.pack_into('>H', r, 0x15, (struct.unpack('>H', bytes(r[0x15:0x17]))[0] & 0xc000) | (int(round(meta['L'])) & 0x3fff))
    r[25] = d[12]; r[26] = d[18]
    r[27:31] = d[29:33]; r[32:34] = d[34:36]
    r[35] = 0; r[36:39] = d[38:41]; r[39] = 0; r[40:43] = d[42:45]
    r[43:45] = d[45:47]; r[46:48] = d[47:49]; r[48:50] = d[49:51]
    return bytes(r)

def rid_rings(recs):
    """BE16@4 (nod A) si BE16@0xd (nod B): indice LOCAL al urmatorului segment RID din inelul nodului (&0x3fff)."""
    adj = collections.defaultdict(list)
    def rn(r, o): return (struct.unpack('>H', r[o:o+2])[0] & 0x3fff, struct.unpack('>H', r[o+2:o+4])[0] & 0x3fff)
    for i, r in enumerate(recs): adj[rn(r, 0)].append(i); adj[rn(r, 9)].append(i)
    out = []
    for i, r in enumerate(recs):
        r = bytearray(r)
        for o, po in ((0, 4), (9, 0xd)):
            ends = adj[rn(r, o)]; k = ends.index(i); nxt = ends[(k+1) % len(ends)]
            fl = struct.unpack('>H', r[po:po+2])[0] & 0xc000
            struct.pack_into('>H', r, po, fl | (nxt & 0x3fff))
        out.append(bytes(r))
    return out

def fit_rid_model(R, dss, rid, dr, rr, nsup=150, seed=4):
    """sabloane RID per clasa (octet modal per pozitie) din perechile RID<->legatura DSS potrivite pe harta originala"""
    import random
    random.seed(seed)
    ss = [s for s in rr if s in dr]; random.shuffle(ss)
    def rn(b, o): return (struct.unpack('>H', b[o:o+2])[0] & 0x3fff, struct.unpack('>H', b[o+2:o+4])[0] & 0x3fff)
    byc = collections.defaultdict(list); allr = []
    for s in ss[:nsup]:
        a, b = dr[s]; ra, rb = rr[s]
        segs = R.super_segs(s); ch, maj = chains(segs); cm = {}
        for A, B, path in ch: cm.setdefault(frozenset((A, B)), path)
        for j in range(ra, rb):
            r = rid[j*50:(j+1)*50]; A = rn(r, 0); B = rn(r, 9); p = cm.get(frozenset((A, B)))
            if not p: continue
            byc[p[0][0]['code']].append(bytes(r)); allr.append(bytes(r))
    mode = lambda rs: bytes(collections.Counter(r[k] for r in rs).most_common(1)[0][0] for k in range(50))
    return dict(ridtmpl={int(c): mode(rs).hex() for c, rs in byc.items()}, riddflt=mode(allr).hex())
