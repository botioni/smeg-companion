import sys,pickle,math,collections,time,random;sys.path.insert(0,'.')
from drsraw import *
from map020_geo import *
t0=time.time()
ways=pickle.load(open('C:/Users/user/smeg/osm/buc.pkl','rb'))
idx=collections.defaultdict(list);W=[]
for w in ways:
    P=[ll_to_xy(*p) for p in w['pts']];W.append(w)
    for a,b in zip(P,P[1:]):
        L=math.hypot(b[0]-a[0],b[1]-a[1]);n=max(1,int(L//25))
        for i in range(n+1):
            x=a[0]+(b[0]-a[0])*i/n;y=a[1]+(b[1]-a[1])*i/n
            idx[(int(x//30),int(y//30))].append((len(W)-1,x,y))
print('idx',len(idx),time.time()-t0,flush=True)
def nearest(p):
    best=(1e9,None);cx,cy=int(p[0]//30),int(p[1]//30)
    for dx in (-1,0,1):
        for dy in (-1,0,1):
            for wi,x,y in idx.get((cx+dx,cy+dy),()):
                d=math.hypot(p[0]-x,p[1]-y)
                if d<best[0]: best=(d,wi)
    return best
tab=collections.defaultdict(collections.Counter);ds=[];dxy=[]
rows=[]
for s,k,raw in blocks((54928,)):
    col,row=pid_to_colrow((k,s%256,s//256))
    for r,g,code,pts in raw: rows.append((col,row,g,code,pts))
random.seed(1);rows=random.sample(rows,min(6000,len(rows)))
print('rows',len(rows),time.time()-t0,flush=True)
for col,row,g,code,pts in rows:
    mid=pts[len(pts)//2];p=(col*1000+mid[0],row*1000+mid[1])
    d,wi=nearest(p);ds.append(d)
    if wi is not None and d<20: tab[g>>24][W[wi]['tags']['highway']]+=1
import statistics
print(len(ds),statistics.median(ds),sum(1 for d in ds if d<20)/len(ds))
for g,c in sorted(tab.items(),key=lambda x:-sum(x[1].values()))[:14]: print(hex(g),c.most_common(6))
