exec(open('osm_match.py').read().split("tab=collections")[0])
import statistics,math as m
rows=[]
for s,k,raw in blocks((54928,)):
    col,row=pid_to_colrow((k,s%256,s//256))
    for r,g,code,pts in raw: rows.append((col,row,g,code,pts))
random.seed(2);rows=random.sample(rows,5000)
ds=[];pairs=[]
for col,row,g,code,pts in rows:
    mid=pts[len(pts)//2];p=(col*1000+mid[0],row*1000+mid[1])
    d,wi=nearest(p);ds.append(d)
    if d<10: pairs.append((g,code,W[wi]['tags'].get('highway')))
print(len(ds),statistics.median(ds),len(pairs))
pickle.dump(pairs,open('C:/Users/user/smeg/osm/pairs.pkl','wb'))
def H(c):
    n=sum(c.values());return -sum(v/n*m.log2(v/n) for v in c.values())
def MI(a,b): return H(collections.Counter(a))+H(collections.Counter(b))-H(collections.Counter(zip(a,b)))
hw=[p[2] for p in pairs];print('H(hw)',round(H(collections.Counter(hw)),2))
res=[]
for sh in range(0,32):
    for wd in (1,2,3,4,5,6):
        v=[(p[0]>>sh)&((1<<wd)-1) for p in pairs]
        res.append((round(MI(v,hw),3),sh,wd))
print(sorted(res,reverse=True)[:12])
