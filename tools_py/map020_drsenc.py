"""Codificator record compact DRS (18 B fixe, fara extrase) - campuri decodate:
x0,y0 (start), xe,ye (final) 10 biti, ptrEnd/ptrStart (12 biti, inele de adiacenta), name (r8), code (clasa 12 biti), shape flag r4&0x40.
Biti inca necunoscuti (r0 biti 6-7, r4 biti 0-5, r9, r10 biti 5-7, r11 biti 0-2, r13 biti 0-3, r14..r17) se iau dintr-un 'template'."""
def fields(r):
    return dict(x0=r[3]|(r[2]&3)<<8, y0=(r[2]>>2)|(r[1]&15)<<6, xe=((r[0]&0x3f)<<4)|(r[1]>>4),
        ye=(r[11]>>3)|((r[10]&0x1f)<<5), pe=(r[5]<<4)|(r[6]>>4), ps=((r[6]&15)<<8)|r[7], name=r[8], code=(r[13]>>4)|(r[12]<<4))
# masca bitilor decodati per octet (restul = 'opac')
KNOWN=[0x3f,0xff,0xff,0xff,0x00,0xff,0xff,0xff,0xff,0x00,0x1f,0xf8,0xff,0xf0]
def encode(f,tmpl,adm=None):
    r=bytearray(tmpl[:18])
    for i,m in enumerate(KNOWN): r[i]&=~m&0xff
    r[3]|=f['x0']&255; r[2]|=((f['x0']>>8)&3)|((f['y0']&0x3f)<<2)
    r[1]|=((f['y0']>>6)&15)|((f['xe']&15)<<4); r[0]|=(f['xe']>>4)&0x3f
    r[11]|=(f['ye']&0x1f)<<3; r[10]|=(f['ye']>>5)&0x1f
    r[5]=f['pe']>>4; r[6]=((f['pe']&15)<<4)|(f['ps']>>8); r[7]=f['ps']&255
    r[8]=f['name']; r[12]=f['code']>>4; r[13]|=(f['code']&15)<<4
    if adm is not None:
        # campuri-indice decodate empiric (§46): r9|(r10>>5)<<8 = ref. strada (11 biti, nenul doar la segmente cu nume, global),
        # r14>>2 = idx adm 1-based (<= nad), r15..r17 = alte indici (semne/liste). Din sablon ar veni valori ale altui bloc -> le zeram,
        # iar idx adm = 1 (sau 0 daca blocul nu are adm).
        r[9]=0; r[10]&=0x1f; r[14]=(adm&0x3f)<<2; r[15]=0; r[16]=0; r[17]=0
    if 'g0' in f: r[4]=(r[4]&0xc0)|((f['g1']&7)<<3)|(f['g0']&7)   # grad nod - 1 (start/final)
    if 'zs' in f:   # altitudini (map020_alt): A = nod final, B = nod start; relativ la baza blocului
        A=int(f['ze']); B=int(f['zs']); a=abs(A); b=abs(B)
        r[15]=((a>>5)&0x1f)|(0x20 if A<0 else 0)
        r[16]=((a&0x1f)<<3)|(0x04 if B<0 else 0)|((b>>8)&3); r[17]=b&255
    return bytes(r)

import struct, collections
CLEAR=[(0,0x40),(4,0x80),(4,0x40),(11,0x01),(11,0x04),(14,0x01),(14,0x02)]
def clean(r):
    r=bytearray(r[:18])
    for i,m in CLEAR: r[i]&=~m&0xff
    return bytes(r)
def build_templates(rows):
    """rows: iterabil de record brute (bytes) cu 'code' = clasa; -> dict code -> template modal (18 B)"""
    by=collections.defaultdict(collections.Counter)
    for r,code in rows: by[code][clean(r)]+=1
    return {c:cnt.most_common(1)[0][0] for c,cnt in by.items()}
def build_block(segs, tmpl, gen, table, f3):
    """segs: list de dict(fields..., shape=[(x,y),...]) in ordinea elementelor; table = bytes tabel (dupa antetul de 10 B)
    ptr-urile pe/ps trebuie sa fie deja pozitii in fluxul de elemente (record + cuvinte forma)."""
    b1=bytearray();b2=bytearray()
    for s in segs:
        t=bytearray(s['tmpl'] if 'tmpl' in s else tmpl[s['code']])
        r=bytearray(encode(s,t,None if 'tmpl' in s else (1 if table[0] else 0)))
        if s['shape']: r[4]|=0x40
        b1+=r
        g=struct.unpack('>I',gen[(s['code']-1)*4:(s['code']-1)*4+4])[0]
        if ((g>>11)&7)<3: b1.append(0)
        zv=s.get('zv')
        for k,(x,y) in enumerate(s['shape']):
            z=zv[k] if zv else 0
            b2+=struct.pack('>I',(x&1023)<<1|(y&1023)<<11|(abs(z)&1023)<<21|(0x80000000 if z<0 else 0)|(1 if k==0 else 0))
    cnt=len(segs)+len(b2)//4
    sh=10+len(table)
    return struct.pack('>5H',sh,cnt,len(b1),len(b2),f3)+table+bytes(b1)+bytes(b2)

def compute_rings(segs):
    """segs: list dict cu x0,y0,xe,ye,shape (puncte intermediare). Seteaza pe/ps = inel ciclic al capetelor incidente pe fiecare nod
    (verificat pe date reale: 99,7% din inele sunt cicluri ce acopera exact capetele incidente). Vecinii din alte blocuri nu sunt tratati."""
    e=0;st=[];en=[]
    for s in segs:
        n=1+len(s['shape']);st.append(e);en.append(e+n-1);e+=n
    nodes=collections.defaultdict(list)
    for i,s in enumerate(segs):
        nodes[(s['x0'],s['y0'])].append((i,'S'));nodes[(s['xe'],s['ye'])].append((i,'E'))
    for nd,ends in nodes.items():
        for k,(i,end) in enumerate(ends):
            j,jend=ends[(k+1)%len(ends)]
            ptr=st[j] if jend=='S' else en[j]
            segs[i]['ps' if end=='S' else 'pe']=ptr
    return segs
