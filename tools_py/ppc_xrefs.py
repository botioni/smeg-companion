import re,struct,bisect,sys
d=open('f_BigQuick_NAV_decompressed.bin','rb').read()
BASE=0x1000000
funcs=[]
for l in open('f_BigQuick_NAV_decompressed.bin.overview.txt',encoding='latin1'):
    m=re.match(r'^([0-9a-f]{8}) +(\S+)',l)
    if m and l[8:9]==' ' and 'params=' in l: funcs.append(int(m.group(1),16))
funcs=sorted(set(funcs))
def fn_of(a):
    i=bisect.bisect_right(funcs,a)-1
    return (funcs[i], funcs[i+1] if i+1<len(funcs) else a+0x100) if i>=0 else (a,a+0x100)
words=struct.unpack('>%dI'%(len(d)//4), d[:len(d)//4*4])
def find_refs(addr):
    hi=(addr>>16)&0xffff; lo=addr&0xffff
    if lo>=0x8000: hi=(hi+1)&0xffff
    out=[]
    for i,w in enumerate(words):
        if (w>>26)==15 and ((w>>16)&0x1f)==0 and (w&0xffff)==hi:
            rd=(w>>21)&0x1f
            for j in range(i+1,min(i+8,len(words))):
                v=words[j]
                op=v>>26
                if op==14 and ((v>>16)&0x1f)==rd and (v&0xffff)==lo: out.append(BASE+i*4); break
                if op==24 and ((v>>21)&0x1f)==rd and (v&0xffff)==lo: out.append(BASE+i*4); break
    return out
def strs_in(a,b):
    res=[]
    for off in range(a-BASE,b-BASE,4):
        i=off//4
        w=words[i]
        if (w>>26)==15 and ((w>>16)&0x1f)==0:
            rd=(w>>21)&0x1f; hi=w&0xffff
            for j in range(i+1,min(i+8,len(words))):
                v=words[j]; op=v>>26
                if (op==14 and ((v>>16)&0x1f)==rd) or (op==24 and ((v>>21)&0x1f)==rd):
                    lo=v&0xffff
                    if op==14 and lo>=0x8000: lo-=0x10000
                    ad=(hi<<16)+lo
                    o=ad-BASE
                    if 0<=o<len(d)-1:
                        s=d[o:o+90].split(b'\0')[0]
                        if len(s)>=4 and all(32<=c<127 or c==10 for c in s): res.append(s.decode())
                    break
    return res
targets={'DELETE config_system':0x02f14af8,'INSERT config_system':0x02f14b14,'UPDATE sw_option':0x02f14bf8,'INSERT sw_option':0x02f14c28,'SELECT sw_option':0x02f15240,'SELECT sw_option WHERE':0x02f1525c,'SELECT config_system':0x02f15298}
seen={}
for name,a in targets.items():
    r=find_refs(a)
    print('##',name,hex(a),'refs:',[hex(x) for x in r])
    for x in r:
        f=fn_of(x); seen[f[0]]=f
for e,(s,t) in sorted(seen.items()):
    print('\n=== FUNC',hex(s),'size',hex(t-s))
    ss=strs_in(s,t)
    print('\n'.join('  '+x[:100] for x in ss[:40]))

print('\n\n######## CALLERS ########')
def callers(t):
    out=[]
    for i,w in enumerate(words):
        if (w>>26)==18 and (w&1)==1:  # bl (LK=1)
            li=w&0x03fffffc
            if li&0x02000000: li-=0x04000000
            if (w&2)==0:
                tgt=BASE+i*4+li
                if tgt==t: out.append(BASE+i*4)
    return out
names={0x112ad3c:'config_system rewrite (DELETE+INSERT)',0x112b990:'sw_option UPDATE',0x112c1d0:'sw_option INSERT',0x112d15c:'SELECT all sw_option',0x112d22c:'SELECT sw_option by name',0x112d2b4:'SELECT sw_option by name(2)',0x112d538:'SELECT config_system',0x112d598:'SELECT config_system(2)',0x112d83c:'SELECT all sw_option(2)'}
seen2={}
for t,n in names.items():
    cs=callers(t)
    print('##',hex(t),n,'callers:',[hex(c) for c in cs][:30])
    for c in cs:
        f=fn_of(c); seen2[f[0]]=f
print()
for e,(s,t) in sorted(seen2.items()):
    if s in names: continue
    print('=== CALLER FUNC',hex(s),'size',hex(t-s))
    for x in strs_in(s,t)[:25]: print('   ',x[:110])

print('\n\n######## POINTER REFS (vtables) ########')
idx={}
for i,w in enumerate(words): idx.setdefault(w,[]).append(BASE+i*4)
for t,n in names.items():
    print('##',hex(t),n,'pointers at:',[hex(x) for x in idx.get(t,[])][:10])
    for p in idx.get(t,[])[:2]:
        i=(p-BASE)//4
        print('   vtable window:',' '.join('%08x'%words[k] for k in range(i-3,i+8)))

print('\n\n######## REAL ENTRIES ########')
def real_entry(a):
    i=(a-BASE)//4
    for k in range(i,i-400,-1):
        if (words[k]>>16)==0x9421: return BASE+k*4 - 0  # stwu r1,-n(r1); mflr usually follows, entry may be here
    return None
for nm,x in [('DELETE config_system',0x112ae88),('UPDATE sw_option',0x112bb80),('INSERT sw_option',0x112c610),('SEL sw_option',0x112d1bc),('SEL sw_option by name',0x112d260),('SEL config_system',0x112d570),('SEL sw_option 2',0x112d89c)]:
    e=real_entry(x)
    cs=callers(e) if e else []
    ptrs=idx.get(e,[]) if e else []
    print('##',nm,'entry',hex(e) if e else None,'bl callers',[hex(c) for c in cs][:12],'ptrs',[hex(p) for p in ptrs][:6])
    for c in cs[:8]:
        f=fn_of(c); print('    caller in',hex(f[0]),'strings:',[s[:50] for s in strs_in(*f)[:6]])
    for p in ptrs[:2]:
        i=(p-BASE)//4; print('    vtable window:',' '.join('%08x'%words[k] for k in range(i-3,i+8)))

print('\n\n######## SANITY ########')
import collections
cnt=collections.Counter()
for i,w in enumerate(words):
    if (w>>26)==18 and (w&3)==1:
        li=w&0x03fffffc
        if li&0x02000000: li-=0x04000000
        cnt[BASE+i*4+li]+=1
print('total bl targets',len(cnt),'top',[(hex(a),c) for a,c in cnt.most_common(3)])
for a in (0x112ad3c,0x112b990,0x112c1d0,0x112d15c):
    near=[(hex(t),c) for t,c in cnt.items() if abs(t-a)<=0x20]
    print(hex(a),'bl near',near)
# any b/bl landing inside these function bodies

print('\n\n######## b / vtable-ish ########')
ent=[0x112ad3c,0x112b990,0x112c1d0,0x112d15c,0x112d22c,0x112d2b4,0x112d538,0x112d598,0x112d83c]
for a in ent:
    bs=[]
    for i,w in enumerate(words):
        if (w>>26)==18 and (w&3)==0:
            li=w&0x03fffffc
            if li&0x02000000: li-=0x04000000
            if BASE+i*4+li==a: bs.append(BASE+i*4)
    # half-word pointer search (lis/addi of the function address itself)
    refs=find_refs(a)
    print(hex(a),'b-jumps',[hex(x) for x in bs],'lis/addi refs',[hex(x) for x in refs][:6])
    # 16-bit-aligned raw 4-byte match anywhere in file (unaligned)
    raw=struct.pack('>I',a); pos=0; hits=[]
    while True:
        pos=d.find(raw,pos)
        if pos<0 or len(hits)>6: break
        hits.append(hex(BASE+pos)); pos+=1
    print('   raw 4B matches:',hits)

print('\n\n######## CONTAINERS ########')
cont={}
for x in [0x112bbe4,0x112bbf8,0x112ceb8,0x112bca4,0x112bcb4,0x112ccb8,0x112ba84,0x112c2d4,0x112a64c,0x27fb8a4,0x27fbaa4,0x27fbcac,0x2807994,0x28125d4]:
    f=fn_of(x); cont.setdefault(f[0],[f,[]])[1].append(hex(x))
for s,((a,b),xs) in sorted(cont.items()):
    print('\n=== FUNC',hex(a),'size',hex(b-a),'refs at',xs)
    for t in strs_in(a,b)[:30]: print('    ',t[:110])
