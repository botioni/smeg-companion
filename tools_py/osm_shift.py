exec(open('osm_match.py').read().split("def nearest")[0])
import numpy as np
pts=np.array([(x,y) for v in idx.values() for _,x,y in v])
print(len(pts),flush=True)
rows=[]
for s,k,raw in blocks((54928,54929,54944)):
    col,row=pid_to_colrow((k,s%256,s//256))
    for r,g,code,p in raw:
        m=p[len(p)//2];rows.append((col*1000+m[0],row*1000+m[1]))
random.seed(3);rows=random.sample(rows,1500)
R=500;B=10;H=np.zeros((2*R//B+1,2*R//B+1))
from scipy.spatial import cKDTree
T=cKDTree(pts)
for x,y in rows:
    for j in T.query_ball_point((x,y),R):
        dx=pts[j][0]-x;dy=pts[j][1]-y
        H[int((dy+R)//B),int((dx+R)//B)]+=1
i=np.unravel_index(H.argmax(),H.shape);print('peak dx,dy (osm-drs)',i[1]*B-R,i[0]*B-R,H.max(),np.median(H))
