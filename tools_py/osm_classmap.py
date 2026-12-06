import sys,pickle,math,collections,random;sys.path.insert(0,'.')
import numpy as np
from scipy.spatial import cKDTree
from drsraw import *
from map020_geo import *
allpairs=[]
for pk,lat,lon in (('buc',44.43,26.10),('cluj',46.77,23.59),('cta',44.18,28.64)):
    ways=pickle.load(open(f'C:/Users/user/smeg/osm/{pk}.pkl','rb'))
    pts=[];meta=[]
    for wi,w in enumerate(ways):
        P=[ll_to_xy(*p) for p in w['pts']]
        for a,b in zip(P,P[1:]):
            L=math.hypot(b[0]-a[0],b[1]-a[1]);n=max(1,int(L//20))
            for i in range(n+1): pts.append((a[0]+(b[0]-a[0])*i/n,a[1]+(b[1]-a[1])*i/n));meta.append((wi,(b[0]-a[0],b[1]-a[1])))
    pts=np.array(pts);T=cKDTree(pts)
    cx,cy=ll_to_xy(lat,lon)
    for dc in range(-3,4):
        for dr in range(-3,4):
            pid,col,row=parcel_of(cx+dc*1000,cy+dr*1000)
            off=M.block_off(pid[2]*256+pid[1],pid[0])
            if not off: continue
            b1,b2=M.block(off);p=0
            for pl,code in M.polylines(b1,b2):
                g=struct.unpack('>I',M.gen[(code-1)*4:(code-1)*4+4])[0]
                m=pl[len(pl)//2];q=(col*1000+m[0],row*1000+m[1])
                d,j=T.query(q)
                if d<10:
                    wi,vec=meta[j];w=ways[wi]
                    a=pl[0];b=pl[-1];same=(b[0]-a[0])*vec[0]+(b[1]-a[1])*vec[1]>=0
                    allpairs.append((w['tags'],g,code,same,pk))
pickle.dump(allpairs,open('C:/Users/user/smeg/osm/classpairs.pkl','wb'))
print(len(allpairs))
