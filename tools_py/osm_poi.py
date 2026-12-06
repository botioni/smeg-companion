"""Extrage POI-uri cu nume din OSM (.pbf) -> pickle [{name, lat, lon, cat, street}].
Mapare tag OSM -> cod categorie PSA (vezi 020_UK.POI: 101 categorii)."""
import sys, pickle, osmium, collections

# cod PSA (decimal) conform 020_UK.POI (idx byte)
CAT = {
 'amenity': {
   'fuel': 10, 'parking': 47, 'parking_entrance': 47, 'parking_space': 47, 'bicycle_parking': 47,
   'hospital': 4, 'clinic': 89, 'doctors': 89, 'dentist': 89, 'pharmacy': 88,
   'school': 2, 'kindergarten': 2, 'college': 1, 'university': 1, 'language_school': 1, 'music_school': 1,
   'bank': 78, 'atm': 79, 'bureau_de_change': 78,
   'police': 77, 'fire_station': 76, 'post_office': 74, 'townhall': 3, 'courthouse': 75, 'embassy': 90,
   'place_of_worship': 102, 'monastery': 102,
   'restaurant': 53, 'fast_food': 53, 'food_court': 53, 'cafe': 94, 'bar': 93, 'pub': 93, 'biergarten': 93,
   'cinema': 68, 'theatre': 83, 'nightclub': 66, 'casino': 67, 'arts_centre': 83, 'community_centre': 82,
   'library': 81, 'bus_station': 50, 'ferry_terminal': 7, 'taxi': 50,
   'car_rental': 9, 'car_sharing': 9, 'car_repair': 11, 'car_wash': 11, 'veterinary': 100,
   'toilets': 103, 'marketplace': 54, 'prison': 77, 'driving_school': 2, 'nursing_home': 89,
   'social_facility': 89, 'childcare': 2, 'animal_shelter': 100, 'fuel_station': 10,
 },
 'tourism': {
   'hotel': 52, 'motel': 52, 'hostel': 95, 'guest_house': 95, 'apartment': 95, 'chalet': 95,
   'camp_site': 96, 'caravan_site': 96, 'attraction': 71, 'viewpoint': 71, 'artwork': 71,
   'museum': 69, 'gallery': 69, 'information': 73, 'zoo': 244, 'theme_park': 60, 'picnic_site': 62,
 },
 'leisure': {
   'park': 62, 'garden': 62, 'nature_reserve': 62, 'playground': 62, 'dog_park': 62,
   'sports_centre': 63, 'fitness_centre': 63, 'stadium': 64, 'golf_course': 61, 'ice_rink': 58,
   'bowling': 59, 'water_park': 60, 'amusement_arcade': 60, 'marina': 8, 'ski_resort': 65,
 },
 'shop': {
   'supermarket': 55, 'convenience': 55, 'greengrocer': 55, 'butcher': 55, 'bakery': 55,
   'fishmonger': 55, 'deli': 55, 'cheese': 55, 'farm': 55,
   'mall': 246, 'department_store': 246, 'variety_store': 246,
   'clothes': 108, 'fashion': 108, 'shoes': 108, 'jewelry': 108, 'boutique': 108, 'bag': 108,
   'electronics': 150, 'computer': 150, 'mobile_phone': 150, 'hifi': 150, 'camera': 150,
   'hardware': 149, 'doityourself': 149, 'garden_centre': 149, 'paint': 149,
   'books': 91, 'newsagent': 91, 'kiosk': 91, 'stationery': 247,
   'sports': 144, 'car': 243, 'car_repair': 11, 'car_parts': 11, 'tyres': 11,
   'furniture': 245, 'interior_decoration': 245, 'houseware': 245, 'kitchen': 245, 'bed': 245,
   'office_supplies': 247, 'copyshop': 247, 'travel_agency': 51, 'insurance': 51, 'estate_agent': 51,
   'beauty': 54, 'hairdresser': 54, 'chemist': 88, 'optician': 89, 'medical_supply': 89,
   'pet': 100, 'florist': 54, 'gift': 54, 'toys': 54, 'music': 54, 'photo': 54, 'alcohol': 55,
   'beverages': 55, 'tobacco': 55, 'confectionery': 55, 'pastry': 55, 'seafood': 55,
 },
 'office': {'government': 101, 'diplomatic': 90, 'administrative': 101, 'company': 51,
            'insurance': 51, 'estate_agent': 51, 'lawyer': 51, 'tax_advisor': 51, 'financial': 78},
 'healthcare': {'hospital': 4, 'clinic': 89, 'doctor': 89, 'dentist': 89, 'pharmacy': 88,
                'laboratory': 89, 'physiotherapist': 89, 'alternative': 89},
 'historic': {'monument': 72, 'memorial': 72, 'castle': 72, 'ruins': 72, 'archaeological_site': 72,
              'fort': 72, 'manor': 72, 'church': 102, 'wayside_cross': 72, 'city_gate': 72},
 'military': {'bunker': 146, 'airfield': 146},
 'highway': {'speed_camera': 41, 'average_speed_camera': 41},
 'enforcement': {'speed_camera': 41, 'average_speed': 41, 'maxspeed': 41},
}

def cat_of(t):
    for k, m in CAT.items():
        if k in t:
            v = m.get(t[k])
            if v: return v
    return None

def main(pbf, la0, lo0, la1, lo1, out):
    la0, lo0, la1, lo1 = map(float, (la0, lo0, la1, lo1))
    keys = list(CAT.keys()) + ['name', 'addr:street', 'brand']
    fp = osmium.FileProcessor(pbf, osmium.osm.NODE | osmium.osm.WAY).with_locations().with_filter(osmium.filter.KeyFilter(*keys))
    seen = set(); pois = []
    for o in fp:
        t = o.tags
        c = cat_of(t)
        if not c: continue
        name = t.get('name') or t.get('brand')
        if not name:
            if c == 41: name = 'RADAR'
            else: continue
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
        k = (name.lower(), round(la, 4), round(lo, 4), c)
        if k in seen: continue
        seen.add(k)
        pois.append(dict(name=name, lat=la, lon=lo, cat=c, street=t.get('addr:street', '')))
    pickle.dump(pois, open(out, 'wb'))
    print('POI', len(pois))
    import collections as C
    print(C.Counter(p['cat'] for p in pois).most_common(30))

if __name__ == '__main__':
    main(*sys.argv[1:7])
