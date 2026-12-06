import struct,sys,collections
f=open(r'C:\Users\user\smeg\analysis_out\map020\extracted\020\020_DET.DRS','rb')
size=f.seek(0,2); f.seek(0)
off=0;n=0;bad=0;hs=collections.Counter();blocks=[]
while off+10<=size and n<2_000_000:
    f.seek(off);h=f.read(10)
    sh,cnt,f1,f2,f3=struct.unpack('>5H',h)
    if sh<10 or sh>2000 or cnt==0: bad+=1;print('bad at',off,h.hex(' '));break
    blocks.append((off,sh,cnt,f1,f2,f3))
    hs[sh]+=1
    off+=sh+f1+f2;n+=1
print(n,off,size,hs.most_common(6))
import pickle;pickle.dump(blocks,open('drs_blocks.pkl','wb'))
