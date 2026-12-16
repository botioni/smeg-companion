"""Legaturi de inel intre parcele vecine (noduri pe marginea parcelei: x/y in {0,1000}).
Decodat pe original: ptr = indicele de element al capatului vecin in blocul VECINULUI (START->primul element, END->ultimul);
inelul unui nod de margine = capetele proprii (ordonate dupa element) + capetele vecinului (ordonate); fiecare capat -> urmatorul.
Caz 2+2 cu capete proprii de acelasi tip si vecine de tip opus: perechi (i<->i), nu inel de 4.
blocks: dict (col,row)->segs cu x0,y0,xe,ye,shape; ps/pe deja puse de compute_rings. Modifica ps/pe pe loc."""
import collections
def _el(segs):
    e=0;st=[];en=[]
    for s in segs:
        n=1+len(s['shape']);st.append(e);en.append(e+n-1);e+=n
    return st,en
def _edge(segs,side):
    """-> {coord_pe_margine: [(i,'S'|'E')]} pentru nodurile de pe latura (side: 'x1000','x0','y1000','y0'), fara colturi"""
    ax,val=(0,1000) if side=='x1000' else (0,0) if side=='x0' else (1,1000) if side=='y1000' else (1,0)
    d=collections.defaultdict(list)
    for i,s in enumerate(segs):
        for end,(x,y) in (('S',(s['x0'],s['y0'])),('E',(s['xe'],s['ye']))):
            c=(x,y)
            if c[ax]!=val: continue
            o=c[1-ax]
            if o in (0,1000): continue
            d[o].append((i,end))
    return d
def apply(blocks):
    info={k:_el(v) for k,v in blocks.items()}
    n=0
    for (c,r),A in blocks.items():
        for side,(dc,dr),oside in (('x1000',(1,0),'x0'),('y1000',(0,1),'y0')):
            B=blocks.get((c+dc,r+dr))
            if B is None: continue
            ea=_edge(A,side);eb=_edge(B,oside)
            sa,na=info[(c,r)];sb,nb=info[(c+dc,r+dr)]
            for o,la in ea.items():
                lb=eb.get(o)
                if not lb: continue
                la=sorted(la,key=lambda t:t[0]);lb=sorted(lb,key=lambda t:t[0])
                def elem(blk_st,blk_en,t): i,e=t;return blk_st[i] if e=='S' else blk_en[i]
                ring=[(0,t) for t in la]+[(1,t) for t in lb]
                if len(la)==2 and len(lb)==2 and la[0][1]==la[1][1] and lb[0][1]==lb[1][1]!=la[0][1]:
                    nxt={0:lb[0],1:la[0],2:lb[1],3:la[1]}
                    order=[(0,la[0]),(0,la[1]),(1,lb[0]),(1,lb[1])]
                    tgt=[(1,lb[0]),(1,lb[1]),(0,la[0]),(0,la[1])]
                else:
                    order=ring;tgt=[ring[(k+1)%len(ring)] for k in range(len(ring))]
                for (w,(i,e)),(w2,t2) in zip(order,tgt):
                    st2,en2=(sa,na) if w2==0 else (sb,nb)
                    p=elem(st2,en2,t2)
                    (A if w==0 else B)[i]['ps' if e=='S' else 'pe']=p
                n+=1
    return n

def set_degrees(blocks):
    """r4 bits 0-2 / 3-5 = (grad nod START / FINAL) - 1 = nr. de ALTE segmente la nod (0 = capat mort); verificat pe original (FORMAT_NOTES §58).
    blocks: dict (col,row)->segs; grad global peste toate blocurile (nodurile de margine se numara cu vecinul)."""
    deg=collections.Counter()
    for (c,r),segs in blocks.items():
        for s in segs:
            deg[(c*1000+s['x0'],r*1000+s['y0'])]+=1; deg[(c*1000+s['xe'],r*1000+s['ye'])]+=1
    for (c,r),segs in blocks.items():
        for s in segs:
            s['g0']=min(7,max(0,deg[(c*1000+s['x0'],r*1000+s['y0'])]-1)); s['g1']=min(7,max(0,deg[(c*1000+s['xe'],r*1000+s['ye'])]-1))
