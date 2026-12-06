"""OSM (cai din osm_extract.py) -> blocuri DRS pe parcele de 1 km.
gen_blocks(ways, classmap) -> {pid:(b0,b1,u): [segs]}   (segs: x0,y0,xe,ye,shape,code,name)"""
import math,json,collections,sys,os
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from map020_geo import *
def dp(pts,tol):
    if len(pts)<3: return pts
    a,b=pts[0],pts[-1];dx,dy=b[0]-a[0],b[1]-a[1];L=math.hypot(dx,dy);dm=-1;im=0
    for i in range(1,len(pts)-1):
        p=pts[i]
        d=math.hypot(p[0]-a[0],p[1]-a[1]) if L==0 else abs(dy*(p[0]-a[0])-dx*(p[1]-a[1]))/L
        if d>dm:dm=d;im=i
    if dm<=tol: return [a,b]
    return dp(pts[:im+1],tol)[:-1]+dp(pts[im:],tol)
def clip_parcels(P):
    """P: lista puncte (x,y) metri harta. -> lista (col,row,[puncte locale float])  bucati taiate la granite de 1000 m"""
    out=[];cur=[P[0]]
    def cell(p): return (int(p[0]//1000),int(p[1]//1000))
    for a,b in zip(P,P[1:]):
        # split segmentul a-b la granitele de parcela
        ts=[0.0,1.0]
        for ax in (0,1):
            lo,hi=sorted((a[ax],b[ax]))
            k=math.floor(lo/1000)+1
            while k*1000<hi:
                ts.append((k*1000-a[ax])/(b[ax]-a[ax]));k+=1
        ts=sorted(set(ts))
        pts=[(a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t) for t in ts]
        for p,q in zip(pts,pts[1:]):
            m=((p[0]+q[0])/2,(p[1]+q[1])/2);c=cell(m)
            if not out or out[-1][0]!=c: out.append((c,[p,q]))
            else: out[-1][1].append(q)
    res=[]
    for c,ps in out:
        res.append((c[0],c[1],[(x-c[0]*1000,y-c[1]*1000) for x,y in ps]))
    return res
def gen_blocks(ways,classmap,tol=1.5,maxshape=120):
    key=lambda p:(round(p[0],7),round(p[1],7))
    cnt=collections.Counter()
    for w in ways:
        for p in w['pts']: cnt[key(p)]+=1
    res=collections.defaultdict(list)
    for w in ways:
        h=w['tags'].get('highway')
        if h not in classmap: continue
        if h=='track' and not w['tags'].get('name'): continue   # piste/drumuri de pamant fara nume: nu ajuta navigatia, umfla harta
        if w['tags'].get('access') in ('private','no') and h in ('service','track'): continue
        ow=w['tags'].get('oneway');jn=w['tags'].get('junction')
        pts=list(w['pts']);dirk=0
        if ow in ('yes','1','true') or jn in ('roundabout','circular') or h in ('motorway','motorway_link'): dirk=1
        elif ow=='-1': dirk=1;pts=pts[::-1]
        # taie la jonctiuni
        chains=[];cur=[pts[0]]
        for p in pts[1:]:
            cur.append(p)
            if cnt[key(p)]>=2 and p is not pts[-1]: chains.append(cur);cur=[p]
        chains.append(cur)
        code=classmap[h][str(dirk)]
        for ch in chains:
            xy=[ll_to_xy(*p) for p in ch]
            for col,row,loc in clip_parcels(xy):
                loc=[(int(round(x)),int(round(y))) for x,y in loc]
                loc=[p for i,p in enumerate(loc) if i==0 or p!=loc[i-1]]
                if len(loc)<2: continue
                loc=dp(loc,tol)
                for i in range(0,len(loc)-1,maxshape):
                    sub=loc[i:i+maxshape+1]
                    pid,_,_=parcel_of(col*1000+500,row*1000+500)
                    res[pid].append(dict(x0=sub[0][0],y0=sub[0][1],xe=sub[-1][0],ye=sub[-1][1],shape=sub[1:-1],code=code,name=0,nm=w['tags'].get('name','')))
    return res
