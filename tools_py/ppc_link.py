"""Linker minimal ET_REL PPC32 BE (db_dwnl_ppc.out) pentru emulare cu unicorn. Adresa runtime = BASE + adresa Ghidra."""
import struct, collections
BASE = 0x10000000
def parse(path):
    f = open(path, 'rb').read()
    shoff = struct.unpack('>I', f[32:36])[0]; shentsize, shnum, shstrndx = struct.unpack('>HHH', f[46:52])
    sh = [struct.unpack('>IIIIIIIIII', f[shoff+i*shentsize:shoff+(i+1)*shentsize]) for i in range(shnum)]
    names = f[sh[shstrndx][4]:sh[shstrndx][4]+sh[shstrndx][5]]
    nm = lambda s: names[s[0]:names.index(b'\0', s[0])].decode()
    secs = {nm(s): (i, s) for i, s in enumerate(sh)}
    return f, sh, secs
def link(path):
    f, sh, secs = parse(path)
    ti, ts = secs['.text']; di, ds = secs['.data']; bi, bs = secs['.bss']
    layout = {ti: 0, di: ts[5] if False else None}
    # Ghidra: .data la 0x10ba68 (= off in fisier); bss dupa
    text_sz = ts[5]; data_off = ds[4]; data_sz = ds[5]
    addr = {ti: 0, di: data_off, bi: data_off + ((data_sz + 15) & ~15)}
    total = addr[bi] + bs[5] + 0x1000
    img = bytearray(total)
    img[0:text_sz] = f[ts[4]:ts[4]+text_sz]; img[data_off:data_off+data_sz] = f[ds[4]:ds[4]+data_sz]
    # simboluri
    sy = sh[secs['.symtab'][0]]; st = sh[secs['.strtab'][0]]
    strt = f[st[4]:st[4]+st[5]]; syms = []
    for k in range(sy[5]//16):
        n, v, sz, info, oth, shn = struct.unpack('>IIIBBH', f[sy[4]+k*16:sy[4]+k*16+16])
        name = strt[n:strt.index(b'\0', n)].decode() if n else ''
        syms.append((name, v, sz, info, shn))
    return f, sh, secs, img, addr, syms
