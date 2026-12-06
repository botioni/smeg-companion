"""Adauga POI-uri OSM in 020POI.DAT + 020DSP.POI si actualizeaza indexul din 020DPA (@4=start, @8=count).

Format verificat:
 - 020POI.DAT: 4 siruri NUL (strada ASCII, strada UTF8, nume ASCII, nume UTF8) + 27 B FACIL_DAT:
   [0]=b0, [1]=b1, [2..3]=macro BE, [4]=01, [5]=categorie, [6]=0, [7..9]=cheie (07b431 = fara segment),
   [10..13]=0, [14]=cod tara, [15..17]=pozitie locala (x=b17|(b16&3)<<8, y=(b16>>2)|(b15&15)<<6),
   [18]=0, [19..23]=ff, [24..26]=ff.
 - 020DSP.POI: 10 B: [0]=01, [1]=categorie, [2..3]=x_super (14 biti), [4..5]=y_super, [6..9]=offset_POI+1 (u32 BE).
 - 020DPA.LZW (decomprimat): 16 B/parcela: @0 offset DRS+1, @4 start DSP (30 biti), @8 count DSP.
python map020_poi.py <folder orig> <pois.pkl> <gen> <out>
"""
import sys, os, struct, pickle, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rs_lzw_fast import rs_fast
from rs_lzw_enc import rs_compress
from map020_geo import ll_to_xy
from map020_names import ascii_up, utf_up

def U16(b, o): return struct.unpack('>H', b[o:o+2])[0]
def U32(b, o): return struct.unpack('>I', b[o:o+4])[0]

def parse_poi(d):
    pos = 0; recs = []
    while pos < len(d):
        st = pos; ss = []
        for k in range(4):
            e = d.index(b'\0', pos); ss.append(d[pos:e]); pos = e + 1
        tail = d[pos:pos+27]; pos += 27
        recs.append((st, ss, tail))
    return recs

def enc_name(s):
    s = s.strip()
    if not s: return b'', b''
    u = utf_up(s); a = ascii_up(u)
    a = a.encode('ascii', 'replace').replace(b'?', b'')
    u = u.encode('utf8')
    return a[:120], u[:160]

def main(orig, patched, pkl, out):
    d = open(orig + '/020POI.DAT', 'rb').read()
    recs = parse_poi(d)
    print('POI vechi', len(recs), flush=True)
    # macro -> cod tara (din POI existente)
    mc = collections.defaultdict(collections.Counter)
    for st, ss, t in recs: mc[t[2] << 8 | t[3]][t[14]] += 1
    macro_country = {m: c.most_common(1)[0][0] for m, c in mc.items()}
    dsp = open(orig + '/020DSP.POI', 'rb').read()
    TR = len(dsp) // 10
    dpa = bytearray(rs_fast(open(patched + '/020DPA.LZW', 'rb').read())[0])
    dps = open(patched + '/020_EX.DPS', 'rb').read()
    nparc = len(dpa) // 16
    # blocuri DSP vechi pe parcela
    blocks = {}
    for j in range(nparc):
        r = dpa[j*16:j*16+16]
        st = U32(r, 4) & 0x3fffffff; cnt = U16(r, 8)
        if st != 0x3fffffff and cnt:
            blocks[j] = dsp[st*10:(st+cnt)*10]
    print('blocuri DSP vechi', len(blocks), 'recorduri', sum(len(b)//10 for b in blocks.values()), flush=True)
    # POI noi OSM
    pois = pickle.load(open(pkl, 'rb'))
    page = [U16(dps, s*20+18) for s in range(len(dps)//20)]
    new_poi = bytearray(); new_dsp = collections.defaultdict(list)
    skipped = 0; added = 0
    for p in pois:
        x, y = ll_to_xy(p['lat'], p['lon'])
        col, row = int(x//1000), int(y//1000)
        b0 = ((row & 15) << 4) | (col & 15)
        b1 = (((row >> 4) & 15) << 4) | ((col >> 4) & 15)
        macro = ((col // 256) + (row // 256) * 28)
        sup = macro*256 + b1
        if sup >= len(page): skipped += 1; continue
        pg = page[sup]
        if pg == 0xffff: skipped += 1; continue
        j = pg*256 + b0
        if j >= nparc: skipped += 1; continue
        lx = max(0, min(999, int(round(x - col*1000))))
        ly = max(0, min(999, int(round(y - row*1000))))
        sa, su = enc_name(p.get('street', ''))
        na, nu = enc_name(p['name'])
        a_off = len(recs)*0 + 0  # placeholder
        off = len(d) + len(new_poi)
        cat = p['cat'] & 0xff
        country = macro_country.get(macro, 0x31)
        tail = bytearray(27)
        tail[0] = b0; tail[1] = b1; tail[2] = (macro >> 8) & 0xff; tail[3] = macro & 0xff
        tail[4] = 1; tail[5] = cat; tail[6] = 0
        tail[7] = 0x07; tail[8] = 0xb4; tail[9] = 0x31
        tail[14] = country
        tail[15] = (ly >> 6) & 0x0f
        tail[16] = ((ly & 0x3f) << 2) | ((lx >> 8) & 3)
        tail[17] = lx & 0xff
        tail[19:24] = b'\xff' * 5; tail[24:27] = b'\xff' * 3
        new_poi += sa + b'\0' + su + b'\0' + na + b'\0' + nu + b'\0' + bytes(tail)
        # DSP: x,y super-local
        xs = (b0 & 15)*1000 + lx; ys = (b0 >> 4)*1000 + ly
        rec = bytes([1, cat, (xs >> 8) & 0x3f, xs & 0xff, (ys >> 8) & 0x3f, ys & 0xff]) + struct.pack('>I', off+1)
        new_dsp[j].append(rec)
        added += 1
    print('POI noi adaugate', added, 'sarite (fara pagina DPA)', skipped, flush=True)
    os.makedirs(out, exist_ok=True)
    # fisier POI nou
    open(out + '/020POI.DAT', 'wb').write(d + bytes(new_poi))
    # reconstruieste DSP + DPA
    out_dsp = bytearray(); pos = 0; nblk = 0
    for j in range(nparc):
        old = blocks.get(j)
        nw = new_dsp.get(j)
        if not old and not nw: continue
        data = (old or b'')
        if nw: data = data + b''.join(nw)
        r = dpa[j*16:j*16+16]
        flags = U32(r, 4) & 0xc0000000
        struct.pack_into('>I', dpa, j*16+4, flags | (pos & 0x3fffffff))
        struct.pack_into('>H', dpa, j*16+8, len(data)//10)
        out_dsp += data; pos += len(data)//10; nblk += 1
    print('DSP nou', pos, 'recorduri, blocuri', nblk, flush=True)
    open(out + '/020DSP.POI', 'wb').write(bytes(out_dsp))
    open(out + '/020DPA.LZW', 'wb').write(rs_compress(bytes(dpa)))
    print('gata', flush=True)

if __name__ == '__main__':
    main(*sys.argv[1:5])
