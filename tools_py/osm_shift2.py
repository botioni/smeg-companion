import sys,pickle,math,collections,random;sys.path.insert(0,'.')
import numpy as np
from scipy.spatial import cKDTree
from drsraw import *
from map020_geo import *
pk,lat,lon=sys.argv[1],float(sys.argv[2]),float(sys.argv[3])
ways=pickle.load(open(pk,'rb'))
pts=[]
for w in ways:
    P=[ll_to_xy(*p) for p in w['pts']]
    for a,b in zip(P,P[1:]):
        L=math.hypot(b[0]-a[0],b[1]-a[1]);n=max(1,int(L//25))
        for i in range(n+1): pts.append((a[0]+(b[0]-a[0])*i/n,a[1]+(b[1]-a[1])*i/n))
pts=np.array(pts);T=cKDTree(pts)
cx,cy=ll_to_xy(lat,lon);rows=[]
for dc in range(-3,4):
    for dr in range(-3,4):
        pid,col,row=parcel_of(cx+dc*1000,cy+dr*1000)
        off=M.block_off(pid[2]*256+pid[1],pid[0])
        if not off: continue
        b1,b2=M.block(off)
        for p,code in M.polylines(b1,b2):
            m=p[len(p)//2];rows.append((col*1000+m[0],row*1000+m[1]))
print(len(rows),len(pts))
random.seed(1);rows=random.sample(rows,min(1500,len(rows)))
def hist(R,B,ox,oy):
    H=np.zeros((2*R//B+1,2*R//B+1))
    for x,y in rows:
        for j in T.query_ball_point((x+ox,y+oy),R):
            H[int((pts[j][1]-y-oy+R)//B),int((pts[j][0]-x-ox+R)//B)]+=1
    i=np.unravel_index(H.argmax(),H.shape);return i[1]*B-R,i[0]*B-R,H.max(),np.median(H)
a=hist(500,10,0,0);print('coarse',a)
b=hist(30,2,a[0],a[1]);print('fine',a[0]+b[0],a[1]+b[1],b[2],b[3])
