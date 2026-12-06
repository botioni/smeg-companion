"""Extrage adrese (addr:housenumber) din OSM -> pickle [{num, street, lat, lon}]."""
import sys, pickle, osmium, collections
def main(pbf, la0, lo0, la1, lo1, out):
    la0, lo0, la1, lo1 = map(float, (la0, lo0, la1, lo1))
    fp = osmium.FileProcessor(pbf, osmium.osm.NODE | osmium.osm.WAY).with_locations().with_filter(
        osmium.filter.KeyFilter('addr:housenumber', 'addr:street', 'addr:place', 'addr:city'))
    seen = set(); outl = []
    for o in fp:
        t = o.tags; num = t.get('addr:housenumber')
        if not num: continue
        street = t.get('addr:street') or t.get('addr:place') or ''
        try:
            if o.is_node():
                la, lo = o.location.lat, o.location.lon
            else:
                ns = [n.location for n in o.nodes if n.location.valid()]
                if not ns: continue
                la = sum(n.lat for n in ns)/len(ns); lo = sum(n.lon for n in ns)/len(ns)
        except Exception:
            continue
        if not (la0 <= la <= la1 and lo0 <= lo <= lo1): continue
        k = (num.lower(), street.lower(), round(la, 5), round(lo, 5))
        if k in seen: continue
        seen.add(k)
        outl.append(dict(num=num, street=street, lat=la, lon=lo))
    pickle.dump(outl, open(out, 'wb'))
    print('adrese', len(outl), 'cu strada', sum(1 for x in outl if x['street']))
    print('numere ne-numerice', sum(1 for x in outl if not x['num'].strip().isdigit()))
if __name__ == '__main__':
    main(*sys.argv[1:7])
