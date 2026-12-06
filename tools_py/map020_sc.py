"""Parser/serializator INSCIV *.S_C decomprimat (numere civice) - round-trip verificat byte-identic.
Bloc  = prefix(4) pid(4) pos(3) + grupuri pana la prima intrare cu bit 0x8000
Grup  = pid(4) [count u16 BE - absent daca primul u16 are biti 0xC000 => grup cu o singura intrare] + intrari
Intrare = u16 BE: 0x8000 = ultima din bloc, 0x4000 = urmeaza NUM_CIV 10 B, idx = &0x3fff (index segment in blocul DRS al pid-ului grupului)
NUM_CIV = 2 x 5 B: u24 LE prim numar, flag (0x80 toate,0x40 par/impar,0x20 semn,0x1f delta high), delta low
"""
import struct
def parse_block(d,p,end):
    groups=[];last=False
    while p<end and not last:
        pid=bytes(d[p:p+4]);p+=4
        v=struct.unpack('>H',d[p:p+2])[0]
        hc=not (v&0xc000)
        if hc: cnt=v;p+=2
        else: cnt=1
        ents=[]
        for _ in range(cnt):
            v=struct.unpack('>H',d[p:p+2])[0];p+=2
            nm=None
            if v&0x4000: nm=bytes(d[p:p+10]);p+=10
            ents.append((v,nm))
            if v&0x8000: last=True
        groups.append((pid,hc,ents))
    return groups,p
def parse_file(d):
    p=0;out=[]
    while p+15<=len(d):
        pre=bytes(d[p:p+4]);pid=bytes(d[p+4:p+8]);pos=bytes(d[p+8:p+11])
        try: g,q=parse_block(d,p+11,len(d))
        except Exception: return out,p
        out.append((pre,pid,pos,g));p=q
    return out,p
def serialize(blocks):
    o=bytearray()
    for pre,pid,pos,groups in blocks:
        o+=pre+pid+pos
        for gp,hc,ents in groups:
            o+=gp
            if hc:o+=struct.pack('>H',len(ents))
            for v,nm in ents:
                o+=struct.pack('>H',v)
                if nm: o+=nm
    return bytes(o)
def num_decode(nm):
    r=[]
    for k in (0,5):
        n=nm[k]|nm[k+1]<<8|nm[k+2]<<16;f=nm[k+3];dl=nm[k+4]
        r.append((n,f,dl))
    return r
