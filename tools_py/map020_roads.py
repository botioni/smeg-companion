"""Decodor retea rutiera nivel '002' din harta PSA/HERE (regiunea 020) -> CSV lat/lon.
Folosire: python map020_roads.py <folder 020 extras> <out.csv.gz>
Format (descoperit prin RE): 020002.DPL = 186368 x 16 B, indexat super*: idx = u16_macro*256 + b1
  record: u32 cum(index primul edge in DRL), u32 ?, u16 count, u32 offset_DEG, u16 ?
020002.DRL = 14 B/edge: u32 nod1, u32 nod2 (4b flag | 14b x | 14b y, metri locali in parcela mare 16 km),
  u16 id, u32 atribut (ffffffff = fara forma / altfel offset in 020002.DEG relativ la offset_DEG-ul parcelei).
Georeferentiere: parcela mare col = (u%28)*256+(b1&15)*16, row = (u//28)*256+(b1>>4)*16 (unitati de 1000 m),
  x = col*1000+xl, y = row*1000+yl; UTM(CM=10.2deg): E = x-3350000, N = y+3100000 (+-1 km).
"""
import struct, sys, gzip, math
G = 28
def utm_inv(E, N, cm, k0=0.9996, a=6378137.0, f=1/298.257223563):
    n=f/(2-f); A=a/(1+n)*(1+n*n/4+n**4/64)
    b=((n/2-2*n*n/3+37*n**3/96),(n*n/48+n**3/15),(17*n**3/480))
    d=((2*n-2*n*n/3-2*n**3),(7*n*n/3-8*n**3/5),(56*n**3/15))
    xi=N/(k0*A); eta=E/(k0*A)
    xp=xi-sum(c*math.sin(2*j*xi)*math.cosh(2*j*eta) for j,c in enumerate(b,1))
    ep=eta-sum(c*math.cos(2*j*xi)*math.sinh(2*j*eta) for j,c in enumerate(b,1))
    chi=math.asin(math.sin(xp)/math.cosh(ep))
    lat=chi+sum(c*math.sin(2*j*chi) for j,c in enumerate(d,1))
    lon=math.radians(cm)+math.atan2(math.sinh(ep),math.cos(xp))
    return math.degrees(lat), math.degrees(lon)
def to_ll(x, y): return utm_inv(x-3350000, y+3100000, 10.2)
def main(folder, out):
    dpl=open(folder+'/020002.DPL','rb').read(); drl=open(folder+'/020002.DRL','rb').read()
    n=0
    with gzip.open(out,'wt') as o:
        o.write('super,lat1,lon1,lat2,lon2,id,attr\n')
        for idx in range(len(dpl)//16):
            r=dpl[idx*16:idx*16+16]
            if r[:4]==b'\xff\xff\xff\xff': continue
            cum,_,cnt,off,_=struct.unpack('>IIHIH',r)
            u,b1=idx//256,idx%256
            ox=((u%G)*256+(b1&15)*16)*1000; oy=((u//G)*256+(b1>>4)*16)*1000
            for i in range(cum,cum+cnt):
                e=drl[i*14:i*14+14]; a,b=struct.unpack('>II',e[:8])
                la1,lo1=to_ll(ox+((a>>14)&0x3fff),oy+(a&0x3fff)); la2,lo2=to_ll(ox+((b>>14)&0x3fff),oy+(b&0x3fff))
                o.write('%d,%.6f,%.6f,%.6f,%.6f,%d,%s\n'%(idx,la1,lo1,la2,lo2,(e[8]<<8)|e[9],e[10:].hex())); n+=1
    print('edges',n)
if __name__=='__main__': main(sys.argv[1], sys.argv[2])
