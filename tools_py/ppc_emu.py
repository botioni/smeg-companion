"""Emulator PPC (unicorn) pentru functiile reale din db_dwnl_ppc.out (SMEG+). Incarca imaginea linkuita (ppc_link), stub-uri Python pentru OS/IO."""
import struct, sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from unicorn import *
from unicorn.ppc_const import *
from ppc_link import link, BASE
R = lambda n: globals()['UC_PPC_REG_%d' % n]
HEAP = 0x30000000; HEAP_SZ = 0x20000000; STACK = 0x50000000; STACK_SZ = 0x100000; STUBS = 0x60000000; SENT = 0x60010000

class Emu:
    def __init__(s, path):
        f, sh, secs, img, addr, syms = link(path)
        s.syms = syms; s.addr = addr; s.f = f; s.secs = secs
        s.uc = Uc(UC_ARCH_PPC, UC_MODE_PPC32 | UC_MODE_BIG_ENDIAN)
        tot = (len(img) + 0xfff) & ~0xfff
        s.uc.mem_map(BASE, tot); s.uc.mem_map(HEAP, HEAP_SZ); s.uc.mem_map(STACK, STACK_SZ); s.uc.mem_map(STUBS, 0x20000)
        s.brk = HEAP; s.commons = {}; s.stub_names = {}; s.handlers = {}; s.symaddr = {}
        for n, v, sz, info, shn in syms:
            if n and shn in addr and (info & 0xf) in (0, 1, 2) and n not in s.symaddr: s.symaddr[n] = BASE + addr[shn] + v
        s._stubaddr = {}
        img = bytearray(img)
        s._reloc(img)
        s.uc.mem_write(BASE, bytes(img))
        for off in range(0, 0x10000, 4): s.uc.mem_write(STUBS + off, struct.pack('>I', 0x4e800020))
        s.uc.hook_add(UC_HOOK_CODE, s._stub_hook, begin=STUBS, end=STUBS + 0x10000)
        s.log = []
        try: s.uc.reg_write(UC_PPC_REG_MSR, s.uc.reg_read(UC_PPC_REG_MSR) | 0x2000)
        except Exception: pass
        s.file = {}   # handle idx -> bytes
    def stub_addr(s, name):
        if name not in s._stubaddr:
            a = STUBS + 4 * len(s._stubaddr); s._stubaddr[name] = a; s.stub_names[a] = name
        return s._stubaddr[name]
    def _reloc(s, img):
        f, secs, syms, addr = s.f, s.secs, s.syms, s.addr
        for relname, tgt in (('.rela.text', '.text'), ('.rela.data', '.data')):
            ri, rs = secs[relname]; ti, ts = secs[tgt]; tb = addr[ti]
            for k in range(rs[5] // 12):
                o, info, ad = struct.unpack('>IIi', f[rs[4]+k*12:rs[4]+k*12+12])
                t = info & 0xff; si = info >> 8; n, v, sz, sinfo, shn = syms[si]
                if shn == 0: S = s.stub_addr(n)
                elif shn in addr: S = BASE + addr[shn] + v
                elif shn == 0xfff2:
                    if n not in s.commons: s.commons[n] = s.alloc(max(sz, 4) + 16)
                    S = s.commons[n]
                else: raise Exception('simbol ' + n + ' shn ' + hex(shn))
                S += ad; P = tb + o
                if t == 1: struct.pack_into('>I', img, P, S & 0xffffffff)
                elif t == 4: struct.pack_into('>H', img, P, S & 0xffff)
                elif t == 5: struct.pack_into('>H', img, P, (S >> 16) & 0xffff)
                elif t == 6: struct.pack_into('>H', img, P, ((S + 0x8000) >> 16) & 0xffff)
                elif t == 26: struct.pack_into('>I', img, P, (S - (BASE + P)) & 0xffffffff)
                else: raise Exception('reloc tip %d' % t)
    # ----- acces memorie/registre
    def r(s, n): return s.uc.reg_read(R(n))
    def w(s, n, v): s.uc.reg_write(R(n), v & 0xffffffff)
    def rd(s, a, n): return bytes(s.uc.mem_read(a, n))
    def wr(s, a, b): s.uc.mem_write(a, bytes(b))
    def u32(s, a): return struct.unpack('>I', s.rd(a, 4))[0]
    def w32(s, a, v): s.wr(a, struct.pack('>I', v & 0xffffffff))
    def sym(s, n): return s.symaddr[n]
    def alloc(s, n):
        a = s.brk; s.brk = (s.brk + n + 15) & ~15
        if s.brk > HEAP + HEAP_SZ: raise MemoryError('heap')
        return a
    def _stub_hook(s, uc, address, size, ud):
        name = s.stub_names.get(address)
        if name is None: return
        h = s.handlers.get(name)
        if h is None: s.log.append('stub nehandluit: ' + name); s.w(3, 0); return
        rv = h(s)
        if rv is not None: s.w(3, rv)
    def override(s, fname, handler):
        """inlocuieste o functie definita in obiect cu un handler Python (hook la adresa ei)"""
        a = s.symaddr[fname]; s.stub_names[a] = fname; s.handlers[fname] = handler
        s.uc.mem_write(a, struct.pack('>I', 0x4e800020))
        s.uc.hook_add(UC_HOOK_CODE, s._stub_hook, begin=a, end=a)
    def call(s, addr, args, maxinsn=500_000_000):
        sp = STACK + STACK_SZ - 0x1000
        s.w(1, sp); s.w(2, 0); s.w(13, 0)
        for i, a in enumerate(args): s.w(3 + i, a)
        s.uc.reg_write(UC_PPC_REG_LR, SENT)
        try: s.uc.emu_start(addr, SENT, count=maxinsn)
        except UcError as ex:
            pc = s.uc.reg_read(UC_PPC_REG_PC); raise RuntimeError('emu %s pc=%x (ghidra %x) lr=%x r3=%x r4=%x r5=%x r30=%x r31=%x' % (ex, pc, pc - BASE + 0x10000, s.uc.reg_read(UC_PPC_REG_LR), s.r(3), s.r(4), s.r(5), s.r(30), s.r(31)))
        return s.r(3)
