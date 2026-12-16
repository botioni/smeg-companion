"""Releaga reteaua de rutare (020_EX.DSS / 020_EX.RID) la geometria NOUA din 020_DET.DRS.

Ideea: blocurile DRS ale parcelor modificate au fost inlocuite din OSM; nodurile sum/red vechi
nu mai coincid cu capetele segmentelor detaliate NOI. Aici fiecare nod sum/red este mutat pe cel
mai apropiat nod DRS nou (grila 500 m), apoi se recalculeaza numaratorile si inelele de adiacenta.
Restul octetilor (clasa GENDET, costuri, viteze, id-uri, restrictii) raman NESCHIMBATI -> semantica
originala a retelei de rutare este pastrata.

Folosire: python map020_snap.py <folder orig 020> <folder patch (DRS nou)> <gendet> <out>
  supers modificate: citite din <folder patch>/supers.txt (scris de map020_patch.py)
"""
import sys, os, struct, collections, math

def node_sum(r, o):
    b = r[o:o+4]
    return (b[3] | ((b[2] & 0x3f) << 8), (b[2] >> 6) | (b[1] << 2) | ((b[0] & 0xf) << 10))
def put_node_sum(r, o, x, y):
    r[o]   = (r[o] & 0xf0) | ((y >> 10) & 0xf)
    r[o+1] = (y >> 2) & 0xff
    r[o+2] = ((x >> 8) & 0x3f) | ((y & 3) << 6)
    r[o+3] = x & 0xff
def node_red(r, o):
    return (struct.unpack('>H', r[o:o+2])[0] & 0x3fff,
            struct.unpack('>H', r[o+2:o+4])[0] & 0x3fff)
def put_node_red(r, o, x, y):
    a = struct.unpack('>H', r[o:o+2])[0] & 0xc000
    b = struct.unpack('>H', r[o+2:o+4])[0] & 0xc000
    r[o:o+2] = struct.pack('>H', a | (x & 0x3fff))
    r[o+2:o+4] = struct.pack('>H', b | (y & 0x3fff))
def ptr_sum(r, o): return (r[o] << 8 | r[o+1]) & 0x3fff
def put_ptr_sum(r, o, v):
    r[o] = (r[o] & 0xc0) | ((v >> 8) & 0x3f); r[o+1] = v & 0xff
def ptr_red(r, o): return struct.unpack('>H', r[o:o+2])[0]

class Grid:
    def __init__(s, pts, cell=500):
        s.c = cell; s.g = collections.defaultdict(list)
        for p in set(pts): s.g[(p[0]//cell, p[1]//cell)].append(p)
    def near(s, p):
        cx, cy = p[0]//s.c, p[1]//s.c; best = None; bd = 1e18
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for q in s.g.get((cx+dx, cy+dy), ()):
                    d = (p[0]-q[0])**2 + (p[1]-q[1])**2
                    if d < bd: bd = d; best = q
        return best, math.sqrt(bd)

_M = None; _Mkey = None
def drs_nodes(folder, gendet, sup):
    """noduri DRS (super coords) ale unui super, din folderul patch-uit."""
    global _M, _Mkey
    from map020_drs import Map020
    if _Mkey != (folder, gendet):
        _M = Map020(folder, gendet); _Mkey = (folder, gendet)
    M = _M
    pts = []
    for k in range(256):
        o = M.block_off(sup, k)
        if not o: continue
        b1, b2 = M.block(o)
        gx, gy = (k & 15) * 1000, (k >> 4) * 1000
        for pl, code in M.polylines(b1, b2):
            pts.append((gx+pl[0][0], gy+pl[0][1]))
            pts.append((gx+pl[-1][0], gy+pl[-1][1]))
    return pts

def dss_ranges(dps):
    n = len(dps)//20; starts = [struct.unpack('>I', dps[s*20:s*20+4])[0] for s in range(n)]
    return starts

def rebuild_range(starts, payloads, total, recsize):
    """starts: lista de inceputuri (0xffffffff = gol); payloads: dict sup->bytes;
    -> (bytes noi, starts noi). Ordinea supers cu date ramane cea din DPS."""
    out = bytearray(); new = list(starts); pos = 0
    for s, a in enumerate(starts):
        if a == 0xffffffff:
            d = payloads.get(s)
            if d:
                new[s] = pos // recsize; out += d; pos += len(d)
            continue
        j = s+1
        while j < len(starts) and starts[j] == 0xffffffff: j += 1
        b = starts[j] if j < len(starts) else total
        data = payloads.get(s)
        if data is None: data = payloads['__get__'](a, b)
        new[s] = pos // recsize; out += data; pos += len(data)
    return bytes(out), new

def main(orig, patched, gendet, out):
    from map020_drs import Map020
    dps = bytearray(open(orig + '/020_EX.DPS', 'rb').read())
    dss = open(orig + '/020_EX.DSS', 'rb').read()
    rid = open(orig + '/020_EX.RID', 'rb').read()
    dss_total = len(dss)//51; rid_total = len(rid)//50
    st = dss_ranges(dps)
    rstart = []
    for s in range(len(dps)//20):
        v = struct.unpack('>I', dps[s*20+4:s*20+8])[0]
        rstart.append(v)
    sups = [int(x, 0) for x in open(patched + '/supers.txt').read().split()]
    print('supers modificate', sups, flush=True)
    # --- DSS ---
    def nextnz(arr, s, total): 
        j = s+1
        while j < len(arr) and arr[j] == 0xffffffff: j += 1
        return (arr[j] if j < len(arr) else total), j
    payload = {}
    rpayload = {}
    stats = {}
    for sup in sups:
        a = st[sup]
        if a == 0xffffffff:
            print('  sup', sup, 'fara DSS'); continue
        b, _ = nextnz(st, sup, dss_total)
        nodes = drs_nodes(patched, gendet, sup)
        G = Grid(nodes)
        recs = [bytearray(dss[i*51:(i+1)*51]) for i in range(a, b)]
        # snap
        snap = {}; maxd = {}
        d = []; rmax = []
        for r in recs:
            mx = 0.0
            for o in (0, 4):
                p = node_sum(r, o)
                if p not in snap:
                    q, dist = G.near(p)
                    snap[p] = q if q is not None else p
                    maxd[p] = dist
                    d.append(dist)
                mx = max(mx, maxd[p])
            rmax.append(mx)
            put_node_sum(r, 0, *snap[node_sum(r, 0)])
            put_node_sum(r, 4, *snap[node_sum(r, 4)])
        # noduri prea departe de reteaua noua -> segment scos din rutare (cost 0 ambele sensuri)
        for i, r in enumerate(recs):
            if rmax[i] > 60:
                r[38:41] = b'\0\0\0'; r[42:45] = b'\0\0\0'
        # inele + numaratori
        adj = collections.defaultdict(list)
        for i, r in enumerate(recs):
            adj[node_sum(r, 0)].append(i)
            adj[node_sum(r, 4)].append(i)
        for i, r in enumerate(recs):
            for o, nd in ((0, node_sum(r, 0)), (4, node_sum(r, 4))):
                ends = adj[nd]; k = ends.index(i)
                nxt = ends[(k+1) % len(ends)]
                put_ptr_sum(r, o+25-0 if o == 0 else 27, nxt)
                deg = len(ends) - 1
                if deg > 7: deg = 7
                if o == 0:
                    r[8] = (r[8] & ~0x1c & 0xff) | (deg << 2)
                else:
                    r[8] = (r[8] & ~0xe0 & 0xff) | (deg << 5)
        payload[sup] = b''.join(recs)
        dd = sorted(d)
        stats[sup] = (len(recs), round(dd[len(dd)//2], 1), round(dd[int(.9*len(dd))], 1),
                      sum(1 for x in d if x > 40))
    print('DSS: %d supers, %d recs, snap med %.1f max %.1f' % (len(stats), sum(v[0] for v in stats.values()),
          sorted(d for v in stats.values() for d in [v[1]])[len(stats)//2], max(v[2] for v in stats.values())), flush=True)
    newdss, newst = rebuild_range(st, {**payload, '__get__': lambda a, b: dss[a*51:b*51]}, dss_total, 51)
    for s in range(len(newst)):
        if newst[s] != 0xffffffff:
            struct.pack_into('>I', dps, s*20, newst[s])
    # --- RID ---
    rst_stats = {}
    for sup in sups:
        a = rstart[sup]
        if a == 0xffffffff: continue
        b, _ = nextnz(rstart, sup, rid_total)
        nodes = drs_nodes(patched, gendet, sup)
        G = Grid(nodes)
        recs = [bytearray(rid[i*50:(i+1)*50]) for i in range(a, b)]
        snap = {}; maxd = {}; rmax = []
        d = []
        for r in recs:
            mx = 0.0
            for o in (0, 9):
                p = node_red(r, o)
                if p not in snap:
                    q, dist = G.near(p); snap[p] = q if q is not None else p; maxd[p] = dist; d.append(dist)
                mx = max(mx, maxd[p])
            rmax.append(mx)
            put_node_red(r, 0, *snap[node_red(r, 0)])
            put_node_red(r, 9, *snap[node_red(r, 9)])
            # lungime noua (BE16 @0x15) + costuri proportionale (@0x23, @0x27)
            x0, y0 = node_red(r, 0); x1, y1 = node_red(r, 9)
            L = int(round(math.hypot(x1-x0, y1-y0)))
            oldL = struct.unpack('>H', r[0x15:0x17])[0] & 0x3fff
            for co in (0x23, 0x27):
                c = struct.unpack('>I', r[co:co+4])[0]
                nc = int(round(c * L / oldL)) if oldL > 0 else c
                struct.pack_into('>I', r, co, min(nc, 0xffffffff))
            hl = struct.unpack('>H', r[0x15:0x17])[0] & 0xc000
            struct.pack_into('>H', r, 0x15, hl | (L & 0x3fff))
            if rmax[-1] > 60:
                r[0x23:0x27] = b'\0\0\0\0'; r[0x27:0x2b] = b'\0\0\0\0'
        adj = collections.defaultdict(list)
        for i, r in enumerate(recs): adj[node_red(r, 0)].append(i); adj[node_red(r, 9)].append(i)
        for i, r in enumerate(recs):
            for o, nd in ((0, node_red(r, 0)), (9, node_red(r, 9))):
                ends = adj[nd]; k = ends.index(i); nxt = ends[(k+1) % len(ends)]
                po = 4 if o == 0 else 0xd
                fl = struct.unpack('>H', r[po:po+2])[0] & 0xc000
                struct.pack_into('>H', r, po, fl | (nxt & 0x3fff))
        rpayload[sup] = b''.join(recs)
        dd = sorted(d)
        rst_stats[sup] = (len(recs), round(dd[len(dd)//2], 1), round(dd[int(.9*len(dd))], 1),
                          sum(1 for x in d if x > 40))
    print('RID: %d supers, %d recs, snap med %.1f max %.1f' % (len(rst_stats), sum(v[0] for v in rst_stats.values()),
          sorted(d for v in rst_stats.values() for d in [v[1]])[len(rst_stats)//2] if rst_stats else 0,
          max((v[2] for v in rst_stats.values()), default=0)), flush=True)
    newrid, newrst = rebuild_range(rstart, {**rpayload, '__get__': lambda a, b: rid[a*50:b*50]}, rid_total, 50)
    for s in range(len(newrst)):
        if newrst[s] != 0xffffffff:
            struct.pack_into('>I', dps, s*20+4, newrst[s])
    os.makedirs(out, exist_ok=True)
    open(out + '/020_EX.DSS', 'wb').write(newdss)
    open(out + '/020_EX.RID', 'wb').write(newrid)
    open(out + '/020_EX.DPS', 'wb').write(bytes(dps))
    print('scris: DSS %d B, RID %d B' % (len(newdss), len(newrid)), flush=True)

if __name__ == '__main__':
    main(*sys.argv[1:5])
