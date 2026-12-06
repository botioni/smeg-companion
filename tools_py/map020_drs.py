"""Decodor strazi detaliate (DET.DRS) din harta PSA/HERE, regiunea 020 (Q4_21_119) -> GeoJSON.
Folosire:  python map020_drs.py <folder 020 extras> <GENDET.DAT extras din GRUPPO_4_CID.DAT> <super_hex> <out.geojson> [cm]
Ex Bucuresti: super = 0xd6*256+0x90 = 54928.
Pipeline (totul verificat pe 3000/3000 blocuri aleatoare: lungimi bloc1/bloc2 si numar segmente exacte):
 1. 020DPA.LZW (RS-LZW, vezi rs_lzw_fast.py) -> pagini de 4096 B = 256 inreg. x 16 B (u32 BE offset_in_DRS+1).
 2. 020_EX.DPS = 186368 x 20 B, indexat super = u16_macro*256 + b1; ultimii 2 octeti (u16 BE) = numar pagina DPA.
 3. parcela (b0) din super -> DPA[page*256+b0] -> offset bloc in 020_DET.DRS.
 4. bloc: antet 5xu16 (sh,cnt,f1,f2,f3); tabel (sh-10 B); bloc1 (f1 B) = inregistrari compacte; bloc2 (f2 B) = cuvinte u32 de forma.
 5. record compact: 18 B fixe + optionale (cod clasa 12 biti = r13>>4|r12<<4 -> GENDET[(cod-1)*4]);
    nod start x=r3|(r2&3)<<8, y=r2>>2|(r1&15)<<6; nod final x=(r0&63)<<4|r1>>4, y=r11>>3|(r10&31)<<5;
    cuvant forma: x=(w>>1)&1023, y=(w>>11)&1023, bit0=1 incepe o forma noua. Coordonate 0..1000 m in parcela de 1000 m.
 6. parcela (b0,b1,u16) -> col=(u%28)*256+(b1&15)*16+(b0&15), row=(u//28)*256+(b1>>4)*16+(b0>>4);
    x=col*1000+xl, y=row*1000+yl; UTM(CM=10.2): E=x-3350000, N=y+3100000 (+-1 km) -> lat/lon WGS84.
"""
import struct, sys, json, math
sys.path.insert(0, __file__.rsplit('/',1)[0] if '/' in __file__ else '.')
from map020_roads import utm_inv
from rs_lzw_fast import rs_fast
G = 28
def to_ll(x, y, cm=10.2): return utm_inv(x-3350000, y+3100000, cm)
class Map020:
    def __init__(s, folder, gendet):
        s.dpa = rs_fast(open(folder+'/020DPA.LZW','rb').read())[0]
        s.ps = open(folder+'/020_EX.DPS','rb').read()
        s.drs = open(folder+'/020_DET.DRS','rb')
        s.gen = open(gendet,'rb').read()
    def page(s, sup): return struct.unpack('>H', s.ps[sup*20+18:sup*20+20])[0]
    def block_off(s, sup, k):
        j = s.page(sup)*256+k
        if j*16+4 > len(s.dpa): return None
        o = struct.unpack('>I', s.dpa[j*16:j*16+4])[0]
        return o-1 if o else None
    def block(s, off):
        s.drs.seek(off); sh,cnt,f1,f2,f3 = struct.unpack('>5H', s.drs.read(10))
        body = s.drs.read(sh-10+f1+f2)
        return body[sh-10:sh-10+f1], body[sh-10+f1:]
    def polylines(s, b1, b2):
        words = [struct.unpack('>I', b2[i*4:i*4+4])[0] for i in range(len(b2)//4)]
        nw = len(words); wi = 0; p = 0; out = []
        while p < len(b1):
            r = b1[p:p+18]
            code = (r[13]>>4)|(r[12]<<4); i = code-1
            g = struct.unpack('>I', s.gen[i*4:i*4+4])[0]
            q = p+18
            if ((g>>11)&7) < 3: q += 1
            if r[11]&1: q += 2
            if r[11]&4: q += 3
            if r[4]&0x80: q += 1
            if r[14]&1: q += 1
            if r[14]&2: q += 1
            if r[0]&0x40:
                q += 1
                if ((g>>14)&7)==0 and (b1[q-1]&1): q += 1
            shape = []
            if r[4]&0x40 and wi < nw:
                shape.append(words[wi]); wi += 1
                while wi < nw and not (words[wi]&1): shape.append(words[wi]); wi += 1
            pts = [(r[3]|((r[2]&3)<<8), (r[2]>>2)|((r[1]&15)<<6))]
            pts += [((w>>1)&1023, (w>>11)&1023) for w in shape]
            pts.append((((r[0]&63)<<4)|(r[1]>>4), (r[11]>>3)|((r[10]&31)<<5)))
            out.append((pts, code))
            p = q
        return out
    def super_geojson(s, sup, cm=10.2):
        u, b1 = sup//256, sup%256
        col0 = (u%G)*256+(b1&15)*16; row0 = (u//G)*256+(b1>>4)*16
        feats = []
        for k in range(256):
            o = s.block_off(sup, k)
            if not o: continue
            bb1, bb2 = s.block(o)
            for pts, code in s.polylines(bb1, bb2):
                co = []
                for x, y in pts:
                    la, lo = to_ll((col0+(k&15))*1000+x, (row0+(k>>4))*1000+y, cm); co.append([round(lo,6), round(la,6)])
                feats.append({"type":"Feature","properties":{"cls":code},"geometry":{"type":"LineString","coordinates":co}})
        return {"type":"FeatureCollection","features":feats}
if __name__ == '__main__':
    m = Map020(sys.argv[1], sys.argv[2]); sup = int(sys.argv[3], 0)
    json.dump(m.super_geojson(sup), open(sys.argv[4], 'w'))
