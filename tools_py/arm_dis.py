import sys
from capstone import *
p='C:/psamap/DATA/db_dwnl_imx6.out'
d=open(p,'rb').read()
def dis(addr,n=60,mode=CS_MODE_ARM):
    md=Cs(CS_ARCH_ARM,mode)
    code=d[addr:addr+n*4]
    out=[]
    for i in md.disasm(code,addr):
        out.append('%08x  %-28s %s %s'%(i.address, i.bytes.hex(), i.mnemonic, i.op_str))
    return out
if __name__=='__main__':
    a=int(sys.argv[1],0);n=int(sys.argv[2]) if len(sys.argv)>2 else 60
    for l in dis(a,n): print(l)
