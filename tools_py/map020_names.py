"""Nume de strazi pentru harta generata: TOP (LZW010.TOP din 49_00 = Bucuresti) + NAMETOP.
Reutilizeaza inregistrarea existenta cu acelasi nume ASCII; altfel adauga o inregistrare noua (clona sablon, pointeri noi 24-bit LE, sirul incepe la ptr-1)."""
import unicodedata,re
PREF=['STRADA','STR.','STR','CALEA','BULEVARDUL','BD.','BD','SOSEAUA','SOS.','ALEEA','INTRAREA','SPLAIUL','PIATA','DRUMUL','FUNDATURA','PRELUNGIREA','PASAJUL','PODUL','SPLAI','DRUM','INTR.','CARTIERUL']
def ascii_up(s):
    s=s.upper().replace('\u0218','S').replace('\u021a','T').replace('\u015e','S').replace('\u0162','T')
    return ''.join(c for c in unicodedata.normalize('NFD',s) if unicodedata.category(c)!='Mn')
def utf_up(s):
    return s.upper().replace('\u015e','\u0218').replace('\u0162','\u021a')
def strip_type(n):
    n=n.strip();a=ascii_up(n)
    for p in sorted(PREF,key=len,reverse=True):
        if a.startswith(p+' ') and len(a)>len(p)+1: return n[len(p)+1:].strip()
    return n
class Names:
    def __init__(s,top,nm):
        s.top=bytearray(top);s.nm=nm;s.n=len(top)//21;s.by={}
        for i in range(s.n):
            r=s.top[i*21:i*21+21];p=int.from_bytes(r[5:8],'little')
            if p<1 or p>len(s.nm): continue
            e=s.nm.index(b'\0',p-1);t=bytes(s.nm[p-1:e]).decode('utf8','replace')
            if t.startswith('@'): continue
            s.by.setdefault(t,i)
        s.tmpl=bytes(s.top[100*21:101*21]);s.new=0;s.hit=0
    def idx(s,osmname):
        n=strip_type(osmname)
        if not n: return None
        a=ascii_up(n)
        if len(a)>60 or '\0' in a: return None
        if a in s.by: s.hit+=1;return s.by[a]
        if s.n > 65534: return None   # indexul TOP se scrie pe u16 in tabela blocului
        u=utf_up(n);pa=len(s.nm)+1;s.nm+=a.encode('ascii','replace')+b'\0'
        if u!=a: pu=len(s.nm)+1;s.nm+=u.encode('utf8')+b'\0'
        else: pu=pa
        r=bytearray(s.tmpl);r[0:2]=b'\xff\xff';r[2:5]=pu.to_bytes(3,'little');r[5:8]=pa.to_bytes(3,'little');r[8:12]=b'\0\0\0\0'
        s.top+=r;s.by[a]=s.n;s.n+=1;s.new+=1
        return s.n-1

class Mgr:
    """(folder,top) dupa adm: TOP = <adm0>_<adm1:02>/TOP/LZW<adm2:03>.TOP; NAMETOP comun per folder."""
    def __init__(m,root,rs_fast):
        m.root=root;m.rf=rs_fast;m.nm={};m.tops={}
    def get(m,adm):
        fo='%d_%02d'%(adm[0],adm[1]);t=adm[2]
        if fo not in m.nm:
            try: m.nm[fo]=bytearray(m.rf(open('%s/%s/TOP/NAMETOP.LZW'%(m.root,fo),'rb').read())[0])
            except OSError: m.nm[fo]=None
        if m.nm[fo] is None: return None
        if (fo,t) not in m.tops:
            fn='%s/%s/TOP/LZW%03d.TOP'%(m.root,fo,t)
            try: m.tops[(fo,t)]=Names(m.rf(open(fn,'rb').read())[0],m.nm[fo])
            except OSError: m.tops[(fo,t)]=None
        return m.tops[(fo,t)]
