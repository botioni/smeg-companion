"""Reconstruieste 020_DET.DRS + 020DPA.LZW din blocurile decodate (extrasele optionale scoase) - test de scriitor complet.
python map020_rebuild.py <folder 020 extras> <gendet> <out dir>"""
import sys,struct,time,os
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from rs_lzw_enc import rs_compress
from rs_lzw_fast import rs_fast
from map020_drsenc import *
def seg_len(r,g,b1,q0):
    q=q0+18
    if ((g>>11)&7)<3: q+=1
    if r[11]&1:q+=2
    if r[11]&4:q+=3
    if r[4]&0x80:q+=1
    if r[14]&1:q+=1
    if r[14]&2:q+=1
    if r[0]&0x40:
        q+=1
        if ((g>>14)&7)==0 and (b1[q-1]&1): q+=1
    return q
def decode_block(raw,gen):
    sh,cnt,f1,f2,f3=struct.unpack('>5H',raw[:10]);table=raw[10:sh]
    b1=raw[sh:sh+f1];b2=raw[sh+f1:sh+f1+f2]
    words=[struct.unpack('>I',b2[i*4:i*4+4])[0] for i in range(len(b2)//4)]
    wi=0;p=0;segs=[]
    while p<len(b1):
        r=b1[p:p+18];code=(r[13]>>4)|(r[12]<<4)
        g=struct.unpack('>I',gen[(code-1)*4:(code-1)*4+4])[0]
        q=seg_len(r,g,b1,p)
        shape=[]
        if r[4]&0x40 and wi<len(words):
            shape.append(words[wi]);wi+=1
            while wi<len(words) and not (words[wi]&1): shape.append(words[wi]);wi+=1
        f=fields(r);f['tmpl']=clean(r);f['shape']=[((w>>1)&1023,(w>>11)&1023) for w in shape];f['wordsraw']=shape
        segs.append(f);p=q
    return segs,table,f3,(sh,cnt,f1,f2,f3)
def main(folder,gendet,out):
    gen=open(gendet,'rb').read()
    dpa=bytearray(rs_fast(open(folder+'/020DPA.LZW','rb').read())[0])
    n=len(dpa)//16
    ents=[(struct.unpack('>I',dpa[j*16:j*16+4])[0],j) for j in range(n)]
    ents=sorted(e for e in ents if e[0])
    src=open(folder+'/020_DET.DRS','rb')
    os.makedirs(out,exist_ok=True)
    dst=open(out+'/020_DET.DRS','wb')
    pos=0;t=time.time();bad=0
    for i,(o,j) in enumerate(ents):
        src.seek(o-1);h=src.read(10);sh=struct.unpack('>H',h[:2])[0];f1,f2=struct.unpack('>HH',h[4:8])
        raw=h+src.read(sh-10+f1+f2)
        segs,table,f3,_=decode_block(raw,gen)
        blk=build_block(segs,None,gen,table,f3)
        dpa[j*16:j*16+4]=struct.pack('>I',pos+1)
        dst.write(blk);pos+=len(blk)
        if i%50000==0: print(i,len(ents),pos,round(time.time()-t),flush=True)
    dst.close()
    print('DRS nou',pos,flush=True)
    open(out+'/020DPA.dec','wb').write(dpa)
    open(out+'/020DPA.LZW','wb').write(rs_compress(bytes(dpa)))
    print('gata',round(time.time()-t),flush=True)
if __name__=='__main__': main(*sys.argv[1:4])
