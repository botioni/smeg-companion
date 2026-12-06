exec(open('osm_match.py').read().split("tab=collections")[0])
import statistics
rows=[]
for s,k,raw in blocks((54928,)):
    col,row=pid_to_colrow((k,s%256,s//256))
    for r,g,code,pts in raw: rows.append((col,row,g,code,pts))
random.seed(2);rows=random.sample(rows,2500)
best=None
for sx in range(-40,41,8):
    for sy in range(-40,41,8):
        c=0
        for col,row,g,code,pts in rows[:600]:
            mid=pts[len(pts)//2];p=(col*1000+mid[0]+sx,row*1000+mid[1]+sy)
            d,wi=nearest(p);c+= d<8
        if best is None or c>best[0]: best=(c,sx,sy)
print('best shift',best,flush=True)
c,sx,sy=best
for sx2 in range(sx-8,sx+9,2):
    for sy2 in range(sy-8,sy+9,2):
        cc=0
        for col,row,g,code,pts in rows[:600]:
            mid=pts[len(pts)//2];p=(col*1000+mid[0]+sx2,row*1000+mid[1]+sy2)
            d,wi=nearest(p);cc+= d<5
        if cc>best[0]: best=(cc,sx2,sy2)
print('refined',best,flush=True)
sx,sy=best[1],best[2]
ds=[];pairs=[]
for col,row,g,code,pts in rows:
    mid=pts[len(pts)//2];p=(col*1000+mid[0]+sx,row*1000+mid[1]+sy)
    d,wi=nearest(p);ds.append(d)
    if d<8: pairs.append((g,code,W[wi]['tags'].get('highway')))
print(len(ds),statistics.median(ds),len(pairs))
pickle.dump((sx,sy,pairs),open('C:/Users/user/smeg/osm/pairs.pkl','wb'))
import math as m
def H(c):
    n=sum(c.values());return -sum(v/n*m.log2(v/n) for v in c.values())
def MI(a,b): return H(collections.Counter(a))+H(collections.Counter(b))-H(collections.Counter(zip(a,b)))
hw=[p[2] for p in pairs]
for sh in range(0,32,1):
    for wd in (1,2,3,4):
        v=[(p[0]>>sh)&((1<<wd)-1) for p in pairs]
        mi=MI(v,hw)
        if mi>0.12: print(sh,wd,round(mi,3))
