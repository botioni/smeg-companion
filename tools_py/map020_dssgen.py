"""Reconstruieste 020_EX.DSS pentru supers modificate din reteaua DRS NOUA (metoda oracol, vezi map020_dss.py / FORMAT_NOTES §48).
python map020_dssgen.py <folder orig 020> <folder patch (DRS nou + supers.txt; DSS/DPS din map020_snap)> <gendet> [model.json]
Scrie in <folder patch>: 020_EX.DSS, 020_EX.DPS. RID ramane cel produs de map020_snap."""
import sys, os, struct, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from map020_dss import *
from map020_snap import rebuild_range, dss_ranges

def main(orig, patched, gendet, model_path=None):
    dps = bytearray(open(patched + '/020_EX.DPS', 'rb').read())
    dss_cur = open(patched + '/020_EX.DSS', 'rb').read()
    odps = open(orig + '/020_EX.DPS', 'rb').read(); odss = open(orig + '/020_EX.DSS', 'rb').read()
    if model_path is None:
        model_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'smegmap_pkg', 'data', 'dss_model.json')
    model = json.load(open(model_path)); model['div0_set'] = set(model.get('div0', []))
    sups = [int(x, 0) for x in open(patched + '/supers.txt').read().split()]
    ost = dss_ranges(odps); cst = dss_ranges(dps)
    total = len(dss_cur)//51; ototal = len(odss)//51
    def nxt(arr, s, tot):
        j = s+1
        while j < len(arr) and arr[j] == 0xffffffff: j += 1
        return arr[j] if j < len(arr) else tot
    # Reader pe folderul patch (DRS nou); are nevoie de DPS/DPA din patch
    rdr = Reader(patched, gendet)
    rid_cur = open(patched + '/020_EX.RID', 'rb').read(); rtotal = len(rid_cur)//50
    rst = [struct.unpack('>I', dps[i*20+4:i*20+8])[0] for i in range(len(dps)//20)]
    rtm = {int(k): bytes.fromhex(v) for k, v in model.get('ridtmpl', {}).items()}; rdf = bytes.fromhex(model['riddflt']) if 'riddflt' in model else None
    payload = {}; rpayload = {}; stat = [0, 0, 0, 0]
    for s in sups:
        segs = rdr.super_segs(s)
        orig = []
        if ost[s] != 0xffffffff:
            a = ost[s]; b = nxt(ost, s, ototal)
            orig = [odss[i*51:(i+1)*51] for i in range(a, b)]
        recs, metas = build_super(segs, orig, model, gid_base=s*4096, with_meta=True)
        if True:
            rr_ = rid_rings([rid_from_dss(d, m, rtm.get(m['code'], rdf)) for d, m in zip(recs, metas) if m['member']])
            if rr_: rpayload[s] = b''.join(rr_); stat[3] += len(rr_)
        stat[0] += len(orig); stat[1] += len(recs)
        if cst[s] == 0xffffffff:
            stat[2] += 1     # super fara DSS in original: interval nou
            if not recs: continue
        payload[s] = b''.join(recs)
    newdss, newst = rebuild_range(cst, {**payload, '__get__': lambda a, b: dss_cur[a*51:b*51]}, total, 51)
    for s in range(len(newst)):
        if newst[s] != 0xffffffff: struct.pack_into('>I', dps, s*20, newst[s])
    newrid, newrst = rebuild_range(rst, {**rpayload, '__get__': lambda a, b: rid_cur[a*50:b*50]}, rtotal, 50)
    for s in range(len(newrst)):
        if newrst[s] != 0xffffffff: struct.pack_into('>I', dps, s*20+4, newrst[s])
    open(patched + '/020_EX.RID', 'wb').write(newrid)
    open(patched + '/020_EX.DSS', 'wb').write(newdss); open(patched + '/020_EX.DPS', 'wb').write(bytes(dps))
    print('DSS rescris: supers %d, recorduri original %d -> nou %d, fara interval DPS %d, fisier %d B; RID nou %d recorduri, fisier %d B' % (len(sups), stat[0], stat[1], stat[2], len(newdss), stat[3], len(newrid)), flush=True)

if __name__ == '__main__':
    main(*sys.argv[1:5])
