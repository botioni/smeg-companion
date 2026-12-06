"""Extrage drumurile (highway=*) dintr-un .osm.pbf intr-un bbox -> pickle de cai [{id,tags,pts:[(lat,lon)...]}].
python osm_extract.py <pbf> <lat0> <lon0> <lat1> <lon1> <out.pkl>"""
import sys,pickle,osmium
KEEP=('highway','name','ref','oneway','junction','maxspeed','bridge','tunnel','lanes','surface','access','area','service')
SKIP={'footway','path','steps','cycleway','pedestrian','bridleway','corridor','proposed','construction','elevator','platform','raceway','bus_guideway','escape'}
def main(pbf,la0,lo0,la1,lo1,out):
    la0,lo0,la1,lo1=map(float,(la0,lo0,la1,lo1))
    ways=[]
    fp=osmium.FileProcessor(pbf,osmium.osm.NODE|osmium.osm.WAY).with_locations().with_filter(osmium.filter.KeyFilter('highway'))
    n=0
    for o in fp:
        if not o.is_way(): continue
        n+=1
        h=o.tags.get('highway')
        if h in SKIP or o.tags.get('area')=='yes': continue
        pts=[]
        ok=False
        try:
            for nd in o.nodes:
                la,lo=nd.lat,nd.lon;pts.append((la,lo))
                if la0<=la<=la1 and lo0<=lo<=lo1: ok=True
        except Exception: continue
        if ok and len(pts)>=2:
            ways.append(dict(id=o.id,tags={k:o.tags.get(k) for k in KEEP if o.tags.get(k) is not None},pts=pts))
    pickle.dump(ways,open(out,'wb'))
    print(n,len(ways))
if __name__=='__main__': main(*sys.argv[1:7])
