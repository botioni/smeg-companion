"""Extrage restrictiile de viraj din OSM (relations type=restriction) -> pickle.
[{restriction, from_way, to_way, via_node, via_lat, via_lon, from_name, to_name}]
"""
import sys, pickle, osmium
def main(pbf, la0, lo0, la1, lo1, out):
    la0, lo0, la1, lo1 = map(float, (la0, lo0, la1, lo1))
    rels = []; wids = set(); nids = set()
    fp = osmium.FileProcessor(pbf, osmium.osm.RELATION).with_filter(osmium.filter.TagFilter(('type', 'restriction')))
    for o in fp:
        t = o.tags
        if t.get('type') != 'restriction': continue
        r = t.get('restriction') or t.get('restriction:motorcar') or t.get('restriction:motor_vehicle')
        if not r: continue
        f = to = via = None
        for m in o.members:
            if m.type == 'w' and m.role == 'from': f = m.ref
            elif m.type == 'w' and m.role == 'to': to = m.ref
            elif m.type == 'n' and m.role == 'via': via = m.ref
        if f is None or to is None or via is None: continue
        rels.append((r, f, to, via)); wids.add(f); wids.add(to); nids.add(via)
    print('relatii', len(rels), 'ways', len(wids), 'nodes', len(nids))
    names = {}; geom = {}; ngeom = {}
    fp = osmium.FileProcessor(pbf, osmium.osm.WAY | osmium.osm.NODE).with_locations().with_filter(
        osmium.filter.IdFilter(list(wids) + list(nids)))
    for o in fp:
        if o.is_way():
            names[o.id] = o.tags.get('name', '')
            geom[o.id] = [(n.lat, n.lon) for n in o.nodes]
        else:
            ngeom[o.id] = (o.location.lat, o.location.lon)
    outl = []
    for r, f, to, via in rels:
        if via not in ngeom or f not in geom or to not in geom: continue
        la, lo = ngeom[via]
        if not (la0 <= la <= la1 and lo0 <= lo <= lo1): continue
        outl.append(dict(restriction=r, from_way=f, to_way=to, via=via, lat=la, lon=lo,
                         from_name=names.get(f, ''), to_name=names.get(to, '')))
    pickle.dump(outl, open(out, 'wb'))
    print('restrictii in bbox', len(outl))
    import collections
    print(collections.Counter(x['restriction'] for x in outl).most_common(12))
if __name__ == '__main__': main(*sys.argv[1:7])
