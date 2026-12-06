import sys,struct,collections,math
sys.path.insert(0,'C:/Users/user/smeg/tools_py')
from map020_drs import *
M=Map020('C:/Users/user/smeg/analysis_out/map020/extracted/020','C:/Users/user/smeg/analysis_out/gendet020.bin')
def blocks(sups):
  for sup in sups:
    for k in range(256):
      off=M.block_off(sup,k)
      if not off: continue
      b1,b2=M.block(off);pl=M.polylines(b1,b2);p=0;raw=[]
      for pts,code in pl:
        g=struct.unpack('>I',M.gen[(code-1)*4:(code-1)*4+4])[0];r=b1[p:p+18];q=p+18
        if ((g>>11)&7)<3: q+=1
        if r[11]&1:q+=2
        if r[11]&4:q+=3
        if r[4]&0x80:q+=1
        if r[14]&1:q+=1
        if r[14]&2:q+=1
        if r[0]&0x40:
            q+=1
            if ((g>>14)&7)==0 and (b1[q-1]&1): q+=1
        raw.append((b1[p:q],g,code,pts));p=q
      yield sup,k,raw
