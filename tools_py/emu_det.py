"""Ruleaza Load_parc_det_lzw (cod PPC real) pe blocuri din 020_DET.DRS. python emu_det.py <out.exe dir ...>"""
import sys, os, struct, random, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ppc_emu import *
from rs_lzw_fast import rs_fast

class DetRunner:
    def __init__(s, exe, folder, gendet, ver=0x89, verdet=0):
        s.e = Emu(exe); e = s.e
        s.gen = open(gendet, 'rb').read(); s.ng = len(s.gen) // 4
        s.drs = open(folder + '/020_DET.DRS', 'rb').read()
        s.dps = open(folder + '/020_EX.DPS', 'rb').read()
        s.dpa = rs_fast(open(folder + '/020DPA.LZW', 'rb').read())[0]
        e.wr(e.sym('verStrutture'), bytes([ver] * 8)); e.wr(e.sym('verDET_DRS'), bytes([verdet] * 8))
        e.wr(e.sym('fhandle_lzw_det'), b'\xaa' * (0x68 * 8))
        s.pos = 0; s.msgs = []
        e.w32(e.sym('trcPrint_ptr'), e.stub_addr('trc')); e.handlers['trc'] = s._trc
        e.override('OSX_seek', s._seek); e.override('OSX_read', s._read)
        e.override('Allocate_block__FlRPv', s._alloc); e.override('Free_block__FRPv', s._free)
        e.override('Get_gen_data_record', s._gen)
        e.handlers['memcmp'] = lambda e_: (lambda a, b, n: (e_.rd(a, n) > e_.rd(b, n)) - (e_.rd(a, n) < e_.rd(b, n)))(e_.r(3), e_.r(4), e_.r(5)) & 0xffffffff
        def memset(e_): a, c, n = e_.r(3), e_.r(4), e_.r(5); e_.wr(a, bytes([c & 255]) * n); return a
        def memcpy(e_): d, sr, n = e_.r(3), e_.r(4), e_.r(5); e_.wr(d, e_.rd(sr, n)); return d
        e.handlers['memset'] = memset; e.handlers['memcpy'] = memcpy
        e.override('snprintf__FPcUiPCce', lambda e_: 0)
        e.handlers['taskIdSelf'] = lambda e_: 1; e.handlers['taskName'] = lambda e_: 0
        e.handlers['printf'] = lambda e_: 0
        e.handlers['MM_TakeSem'] = lambda e_: 0; e.handlers['MM_GiveSem'] = lambda e_: 0
        s.fn = e.sym('Load_parc_det_lzw__FP18TYPE_EL_PARC_TABLERPvT1PUlT3')
        s.par = e.alloc(0x200); s.o2 = e.alloc(16); s.o3 = e.alloc(16); s.o4 = e.alloc(16); s.o5 = e.alloc(16)
        s.mark = e.brk
    def _trc(s, e): 
        a = e.r(4); m = e.rd(a, 120).split(b'\0')[0].decode('latin1'); s.msgs.append((e.r(3), m)); return 0
    def _seek(s, e): s.pos = e.r(4); return 0
    def _read(s, e):
        n = e.r(4); buf = e.r(5); pn = e.r(6); d = s.drs[s.pos:s.pos+n]; e.wr(buf, d); e.w32(pn, len(d)); s.pos += len(d); return 0
    def _alloc(s, e):
        n = e.r(3); p = e.alloc(max(n, 4) + 16); e.w32(e.r(4), p); return 1
    def _free(s, e): e.w32(e.r(3), 0); return 1
    def _gen(s, e):
        c = e.r(4)
        if c < 1 or c > s.ng: return 0
        e.wr(e.r(5), s.gen[(c-1)*4:(c-1)*4+4] + b'\0' * 12); return 1
    def offset(s, sup, b0):
        pg = struct.unpack('>H', s.dps[sup*20+18:sup*20+20])[0]; j = pg*256 + b0
        if j*16+4 > len(s.dpa): return 0
        return struct.unpack('>I', s.dpa[j*16:j*16+4])[0]
    def run(s, off):
        e = s.e; e.brk = s.mark; s.msgs = []; e.log = []
        e.wr(s.par, bytes(0x200)); e.wr(s.par + 0x24, struct.pack('>I', off)); e.wr(s.par + 9, b'\0')
        for p in (s.o2, s.o3, s.o4, s.o5): e.w32(p, 0)
        rv = e.call(s.fn, [s.par, s.o2, s.o3, s.o4, s.o5])
        n = struct.unpack('>I', e.rd(s.par + 0xc, 4))[0]
        return rv, n, e.u32(s.o3), list(s.msgs), list(e.log)

if __name__ == '__main__':
    exe, folder, gendet = sys.argv[1:4]; N = int(sys.argv[4]) if len(sys.argv) > 4 else 50
    ver = int(sys.argv[5], 0) if len(sys.argv) > 5 else 0x89
    r = DetRunner(exe, folder, gendet, ver=ver)
    sups = [int(x, 0) for x in open(sys.argv[6]).read().split()] if len(sys.argv) > 6 else list(range(len(r.dps) // 20)); random.seed(1); random.shuffle(sups)
    c = collections.Counter(); done = 0
    for sup in sups:
        for b0 in range(256):
            o = r.offset(sup, b0)
            if not o: continue
            hdr = struct.unpack('>5H', r.drs[o-1:o+9]); rv, n, rec, msgs, log = r.run(o)
            c[('rv', rv)] += 1; c[('n_ok', n == hdr[1])] += 1
            if rv != 3 or msgs or log: c['msgs'] += 1; print(sup, b0, 'rv', rv, 'n', n, hdr, msgs[:2], log[:2])
            done += 1
            if done >= N: break
        if done >= N: break
    print(dict(c))
