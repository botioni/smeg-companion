import struct,sys
def rs_fast(d):
    unc=struct.unpack("<I",d[10:14])[0]; buf=d[14:]; n=len(buf)
    out=bytearray(); pos=0; acc=0; accb=0; blocks=0
    def fresh(): return [bytes([i]) for i in range(256)]+[b'',b'']
    while len(out)<unc:
        table=fresh(); nxt=258; width=9; prev=None; blocks+=1
        if blocks>1:
            # skip 16 bits after byte alignment: handled by caller below
            pass
        while True:
            while accb<width:
                if pos>=n: return bytes(out),'eof'
                acc=(acc<<8)|buf[pos]; pos+=1; accb+=8
            c=(acc>>(accb-width))&((1<<width)-1); accb-=width; acc&=(1<<accb)-1
            if c==256:
                if prev is None: continue
                table=fresh(); nxt=258; width=9; prev=None; continue
            if c==257: return bytes(out),'eod'
            if c<nxt: e=table[c]
            elif c==nxt and prev is not None: e=prev+prev[:1]
            else: return bytes(out),'bad'
            out+=e
            if prev is not None:
                if nxt<len(table): table[nxt]=prev+e[:1]
                else: table.append(prev+e[:1])
                nxt+=1
            prev=e
            if nxt>=(1<<width) and width<10: width+=1
            if nxt>=1024:
                # align to byte, then skip 16 bits
                accb-=accb%8; acc&=(1<<accb)-1
                skip=16
                while skip>0:
                    if accb>=8: accb-=8; acc&=(1<<accb)-1; skip-=8
                    else:
                        if pos>=n: return bytes(out),'eof'
                        acc=(acc<<8)|buf[pos]; pos+=1; accb+=8
                break
    return bytes(out),'done'
if __name__=="__main__":
    d=open(sys.argv[1],'rb').read()
    o,st=rs_fast(d); print(len(o),st)
    open(sys.argv[2],'wb').write(o)
