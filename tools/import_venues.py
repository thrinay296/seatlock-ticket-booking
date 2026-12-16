"""Normalize an ODbL Overpass export into a reviewable SeatLock snapshot."""
import math, json, re, sys
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'src/main/resources/data'
cities=json.loads((root/'cities.json').read_text(encoding='utf8'))
def distance(a,b):
    return 111*math.hypot(a['lat']-b['lat'],(a['lon']-b['lon'])*math.cos(math.radians(b['lat'])))
def key(name):
    return re.sub(r'[^\w]','',name.casefold())
source=json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))
if source.get('remark'):raise ValueError('Incomplete Overpass response')
venues=[]
for item in source['elements']:
    tags=item['tags']
    name=tags.get('name:en') or tags.get('name','')
    name=' '.join(name.split())
    if tags.get('amenity')!='cinema' or not name or re.search(r'closed|demolished|abandoned|defunct|under construction|permanently|^cinema$|^theatre$',name,re.I):continue
    point=item.get('center',item)
    if not 6<point['lat']<38 or not 67<point['lon']<98:continue
    city=min((c for c in cities if c['lat']),key=lambda c:distance(point,c))
    label=tags.get('addr:city','').strip()
    aliases={'Bangalore':'Bengaluru','Bombay':'Mumbai','Calcutta':'Kolkata','Madras':'Chennai','Gurgaon':'Gurugram','Secunderabad':'Secunderabad','Pondicherry':'Puducherry','Mysore':'Mysuru','Trivandrum':'Thiruvananthapuram'}
    annotated=next((c for c in cities if c['name'].casefold()==aliases.get(label,label).casefold()),None)
    if annotated and distance(point,annotated)<25:city=annotated
    elif distance(point,city)> (13 if city['name'] in ['Bengaluru','Mumbai','Hyderabad','Chennai','Kolkata','Pune','Delhi','Ahmedabad'] else 6) or label and not annotated:continue
    if any(distance(point,v)<0.12 or (key(v['name'])==key(name) and distance(point,v)<1.5) for v in venues):continue
    address=tags.get('addr:full') or ', '.join(tags[k] for k in ('addr:housenumber','addr:street','addr:suburb','addr:postcode') if tags.get(k))
    venues.append(dict(name=name,city=city['name'],lat=point['lat'],lon=point['lon'],address=address or None,chain=tags.get('brand'),source=f"https://www.openstreetmap.org/{item['type']}/{item['id']}",verified=source['osm3s']['timestamp_osm_base'][:10],screens=int(tags['screen']) if tags.get('screen','').isdigit() and 0<int(tags['screen'])<100 else None))
print(len(venues),len(set(v['city'] for v in venues)))
(root/'venues.json').write_text(json.dumps(venues,ensure_ascii=False,indent=1),encoding='utf8')
