"""Altitudini DRS (decodate din Load_parc_det_lzw + Get_seg_data_path_3_eco, vezi FORMAT_NOTES §58).
Per segment: B = altitudinea nodului de START, A = altitudinea nodului FINAL (10 biti + semn, relativ la baza blocului = f3 din antet),
r15 bit0-4 | r16>>3 = A, r15 bit5 = semn A, r16 bit0-1 | r17 = B, r16 bit2 = semn B; varfurile de forma au z in cuvantul de forma (biti 21-30, semn bit 31).
Acest modul copiaza altitudinile din blocurile ORIGINALE (aceeasi parcela + vecine din aceeasi super-parcela) pe geometria noua."""
import struct, collections, math
from map020_rebuild import decode_block

def block_points(raw, gen):
    """-> (f3, [(x, y, z_abs)]) in coordonate locale de parcela (0..1000 m)"""
    segs, table, f3, hd = decode_block(raw, gen)
    pts = []
    for x in segs:
        t = x['tmpl']
        A = (t[16] >> 3) | ((t[15] & 0x1f) << 5); A = -A if (t[15] >> 5) & 1 else A
        B = ((t[16] & 3) << 8) | t[17]; B = -B if (t[16] >> 2) & 1 else B
        pts.append((x['x0'], x['y0'], f3 + B)); pts.append((x['xe'], x['ye'], f3 + A))
        for w, (sx, sy) in zip(x['wordsraw'], x['shape']):
            z = (w >> 21) & 0x3ff; z = -z if w >> 31 else z
            pts.append((sx, sy, f3 + z))
    return f3, pts

class AltSampler:
    CELL = 100.0
    def __init__(s, pts):
        s.g = collections.defaultdict(list)
        for x, y, z in pts: s.g[(int(x // s.CELL), int(y // s.CELL))].append((x, y, z))
        s.mean = sum(p[2] for p in pts) / len(pts) if pts else None
    def at(s, x, y):
        cx, cy = int(x // s.CELL), int(y // s.CELL); c = []
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for p in s.g.get((cx + dx, cy + dy), ()):
                    d = math.hypot(p[0] - x, p[1] - y)
                    if d <= 150: c.append((d, p[2]))
        if not c: return s.mean
        c.sort(); c = c[:4]
        if c[0][0] < 1.0: return c[0][1]
        w = [1.0 / (d + 5.0) ** 2 for d, z in c]
        return sum(wi * z for wi, (d, z) in zip(w, c)) / sum(w)

def _clamp(v): return max(-1023, min(1023, int(round(v))))

def assign(segs, f3, sampler):
    """pune pe fiecare segment 'zs' (start), 'ze' (final), 'zv' (lista z pentru varfurile de forma), relativ la f3"""
    if sampler is None or sampler.mean is None: return
    def z(x, y): return _clamp(sampler.at(x, y) - f3)
    for s in segs:
        s['zs'] = z(s['x0'], s['y0']); s['ze'] = z(s['xe'], s['ye'])
        s['zv'] = [z(px, py) for px, py in s['shape']]

class BlockAltCache:
    """puncte de altitudine ale blocului (j) + 8 vecine din aceeasi super-parcela (DPA: pg*256 + b0, b0 = rand<<4 | coloana)"""
    def __init__(s, read_block_at, dpa0, gen, maxn=6000):
        s.rb = read_block_at; s.dpa = dpa0; s.gen = gen; s.cache = collections.OrderedDict(); s.maxn = maxn
    def _pts(s, jj):
        if jj in s.cache: s.cache.move_to_end(jj); return s.cache[jj]
        o = struct.unpack('>I', s.dpa[jj*16:jj*16+4])[0] if jj*16+4 <= len(s.dpa) else 0
        r = None
        if o:
            try: r = block_points(s.rb(o), s.gen)[1]
            except Exception: r = None
        s.cache[jj] = r
        if len(s.cache) > s.maxn: s.cache.popitem(last=False)
        return r
    def sampler(s, j):
        pg, b0 = divmod(j, 256); row, col = b0 >> 4, b0 & 15; pts = []
        for dr in (-1, 0, 1):
            for dc in (-1, 0, 1):
                rr, cc = row + dr, col + dc
                if not (0 <= rr < 16 and 0 <= cc < 16): continue
                p = s._pts(pg * 256 + (rr << 4 | cc))
                if p: pts += [(x + dc * 1000, y + dr * 1000, z) for x, y, z in p]
        return AltSampler(pts) if pts else None
