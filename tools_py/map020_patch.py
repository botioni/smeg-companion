"""Inlocuieste in harta blocurile DRS ale parcelelor date cu blocuri generate (OSM). Restul blocurilor sunt copiate NEMODIFICAT.
python map020_patch.py <folder 020 extras> <gendet> <osm.pkl> <classmap.json> <out dir>"""
import sys,os,struct,pickle,json,time
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from rs_lzw_enc import rs_compress
from rs_lzw_fast import rs_fast
from map020_drsenc import *
from map020_gen import gen_blocks
from map020_geo import *
from map020_names import Mgr
from map020_alt import BlockAltCache, assign as assign_alt
def gen_multi(pkls, cm):
    res={}
    for p in pkls.split(','):
        ways=pickle.load(open(p,'rb'))
        g=gen_blocks(ways,cm); del ways
        for pid,segs in g.items(): res.setdefault(pid,[]).extend(segs)
        del g
    return res

def main(folder,gendet,pkls,cmfile,out):
    gen=open(gendet,'rb').read();cm=json.load(open(cmfile))
    MG=Mgr(folder,rs_fast)
    t0=time.time();new=gen_multi(pkls,cm);print('parcele',len(new),sum(len(v) for v in new.values()),time.time()-t0,flush=True)
    os.makedirs(out,exist_ok=True)
    supers=sorted({pid[2]*256+pid[1] for pid in new})
    open(out+'/supers.txt','w').write(' '.join(str(x) for x in supers))
    with open(out+'/parcels.txt','w') as pf:
        for b0,b1,macro in new: pf.write('%d %d %d\n'%(b0,b1,macro))
    dps=open(folder+'/020_EX.DPS','rb').read()
    dpa=bytearray(rs_fast(open(folder+'/020DPA.LZW','rb').read())[0])
    dpa0=bytes(dpa)
    src=open(folder+'/020_DET.DRS','rb')
    def j_of(pid):
        s=pid[2]*256+pid[1]
        if s*20+20>len(dps): return None
        pg=struct.unpack('>H',dps[s*20+18:s*20+20])[0]
        if pg==0xffff: return None
        return pg*256+pid[0]
    def read_block(off):
        src.seek(off-1);h=src.read(10);sh=struct.unpack('>H',h[:2])[0];f1,f2=struct.unpack('>HH',h[4:8])
        return h+src.read(sh-10+f1+f2)
    altc=BlockAltCache(read_block,dpa0,gen)
    # templates: modal pe clasa din blocurile originale ale parcelelor inlocuite
    rows=[]
    todo={}
    skipped=0
    for pid,segs in new.items():
        j=j_of(pid)
        if j is None or j*16+4>len(dpa): skipped+=1;continue
        todo[j]=(pid,segs)
    print('inlocuibile',len(todo),'sarite',skipped,flush=True)
    def seg_len(r,g,b1,q0):
        q=q0+18
        if ((g>>11)&7)<3:q+=1
        if r[11]&1:q+=2
        if r[11]&4:q+=3
        if r[4]&0x80:q+=1
        if r[14]&1:q+=1
        if r[14]&2:q+=1
        if r[0]&0x40:
            q+=1
            if ((g>>14)&7)==0 and (b1[q-1]&1):q+=1
        return q
    for j,(pid,segs) in list(todo.items())[:200]:
        o=struct.unpack('>I',dpa[j*16:j*16+4])[0]
        if not o: continue
        raw=read_block(o);sh,cnt,f1,f2,f3=struct.unpack('>5H',raw[:10]);b1=raw[sh:sh+f1];p=0
        while p<len(b1):
            r=b1[p:p+18];code=(r[13]>>4)|(r[12]<<4);g=struct.unpack('>I',gen[(code-1)*4:(code-1)*4+4])[0]
            rows.append((bytes(r),code));p=seg_len(r,g,b1,p)
    T=build_templates(rows)
    # sabloane lipsa -> cel mai apropiat cod
    allcodes={c for h in cm.values() for c in h.values()}
    for c in allcodes:
        if c not in T: print('LIPSA sablon clasa',c); T[c]=next(iter(T.values()))
    import map020_cross
    for jj,(pp,sgs) in todo.items(): compute_rings(sgs)
    cb={pid_to_colrow(pp):sgs for jj,(pp,sgs) in todo.items()}
    print('noduri de margine legate:',map020_cross.apply(cb),flush=True)
    map020_cross.set_degrees(cb)
    ents=sorted((struct.unpack('>I',dpa[j*16:j*16+4])[0],j) for j in range(len(dpa)//16))
    ents=[e for e in ents if e[0]]
    os.makedirs(out,exist_ok=True);dst=open(out+'/020_DET.DRS','wb');pos=0;nrep=0
    dflt=None
    for i,(o,j) in enumerate(ents):
        raw=read_block(o)
        if j in todo:
            pid,segs=todo.pop(j)
            sh,cnt,f1,f2,f3=struct.unpack('>5H',raw[:10]);tb=raw[10:sh]
            nad=tb[0] if tb else 0;adm=tb[1:1+7*nad] if nad else b''
            a=[];NM=MG.get(adm[:3]) if nad and len(adm)>=3 else None
            if NM:
                ids={}
                for sg in segs:
                    if sg.get('nm'):
                        k=NM.idx(sg['nm'])
                        if k is not None: ids[sg['nm']]=k
                a=[k for k in sorted(set(ids.values())) if 0<=k<=65535][:250]
                for sg in segs: sg['name']=(a.index(ids[sg['nm']])+1) if sg.get('nm') in ids and ids[sg['nm']] in a else 0
            table=bytes([nad])+adm+struct.pack('>H',len(a))+b''.join(struct.pack('>H',k) for k in a)+struct.pack('>H',0)+b'\0\0\0\0'
            assign_alt(segs,f3,altc.sampler(j))
            raw=build_block(segs,T,gen,table,f3);nrep+=1
        dpa[j*16:j*16+4]=struct.pack('>I',pos+1);dst.write(raw);pos+=len(raw)
    # parcele noi (slot DPA gol, dar pagina DPS exista): bloc adaugat la coada DRS
    nnew=0
    for j,(pid,segs) in list(todo.items()):
        pg=j//256; base=None
        for k in range(256):
            jj=pg*256+k
            if jj==j: continue
            o=struct.unpack('>I',dpa0[jj*16:jj*16+4])[0]
            if o:
                base=read_block(o); break
        if base is None: continue
        sh,cnt,f1,f2,f3=struct.unpack('>5H',base[:10]);tb=base[10:sh]
        nad=tb[0] if tb else 0;adm=tb[1:1+7*nad] if nad else b''
        a=[];NM=MG.get(adm[:3]) if nad and len(adm)>=3 else None
        if NM:
            ids={}
            for sg in segs:
                if sg.get('nm'):
                    k=NM.idx(sg['nm'])
                    if k is not None: ids[sg['nm']]=k
            a=[k for k in sorted(set(ids.values())) if 0<=k<=65535][:250]
            for sg in segs: sg['name']=(a.index(ids[sg['nm']])+1) if sg.get('nm') in ids and ids[sg['nm']] in a else 0
        table=bytes([nad])+adm+struct.pack('>H',len(a))+b''.join(struct.pack('>H',k) for k in a)+struct.pack('>H',0)+b'\0\0\0\0'
        compute_rings(segs)
        assign_alt(segs,f3,altc.sampler(j))
        raw=build_block(segs,T,gen,table,f3)
        dpa[j*16:j*16+4]=struct.pack('>I',pos+1);dst.write(raw);pos+=len(raw);nnew+=1
    dst.close()
    print('inlocuite',nrep,'noi adaugate',nnew,'DRS',pos,flush=True)
    open(out+'/020DPA.LZW','wb').write(rs_compress(bytes(dpa)))
    import shutil
    if os.path.abspath(folder)!=os.path.abspath(out) and not os.path.exists(out+'/020_EX.DPS'):
        shutil.copyfile(folder+'/020_EX.DPS',out+'/020_EX.DPS')
    for (fo,t),N in MG.tops.items():
        if N and N.new:
            os.makedirs(out+'/'+fo+'/TOP',exist_ok=True)
            open('%s/%s/TOP/LZW%03d.TOP'%(out,fo,t),'wb').write(rs_compress(bytes(N.top)))
    for fo,nmb in MG.nm.items():
        if nmb and any(N and N.new for (f,_),N in MG.tops.items() if f==fo): open('%s/%s/TOP/NAMETOP.LZW'%(out,fo),'wb').write(rs_compress(bytes(nmb)))
    print('nume: reutilizate',sum(N.hit for N in MG.tops.values() if N),'noi',sum(N.new for N in MG.tops.values() if N),flush=True)
    print('gata',round(time.time()-t0),flush=True)
if __name__=='__main__': main(*sys.argv[1:6])
