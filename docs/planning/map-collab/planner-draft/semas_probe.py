"""Run from repository root with a SEMAS Jeonbuk CSV or nationwide ZIP. No API key."""
import csv
import hashlib
import io
import json
import math
import re
import sys
import unicodedata
import zipfile
from collections import Counter
from pathlib import Path

# Visit Jeonju bibimbap page, all twelve rows with an explicit street address.
reference = """교동석갈비 태조로 26
만월 최명희길 3
동문원 동문길 91
풍남문비빔밥 풍남문2길 53
백련시래꽃 정언신로 5
원일옥 태진로 79
가본집 오공로 43-40
터줏골 팽나무4길 12
정주분식 권삼득로 247-3
목화식당 건산로 74-2
상록수회관 가리내로 42-35
달세뇨분식 팔달로 330-9"""
seed = json.loads(Path('scripts/seed-reviews/all_hanoks_1080.json').read_text())
center = next(x['coordinates'] for x in seed if x['placeId']=='p-tourapi-264284')

def distance(lat, lon):
    a,b,c,d = map(math.radians,(center['lat'],center['lng'],lat,lon))
    return 12742000*math.asin(math.sqrt(math.sin((a-c)/2)**2+
                              math.cos(a)*math.cos(c)*math.sin((b-d)/2)**2))

def norm(x):
    return re.sub(r'[\W_]+','',unicodedata.normalize('NFKC',x).lower())

def read(path):
    if not zipfile.is_zipfile(path):
        return Path(path).read_bytes()
    with zipfile.ZipFile(path) as z:
        names=[n for n in z.namelist() if '_전북_' in n and n.endswith('.csv')]
        assert len(names)==1, names
        return z.read(names[0])

raw=read(sys.argv[1])
print('SHA256',hashlib.sha256(raw).hexdigest(),center)
rows=csv.reader(io.TextIOWrapper(io.BytesIO(raw),encoding='utf-8-sig'))
header=next(rows)
assert [header[i] for i in (0,1,2,3,5,7,14,31,37,38)]==[
    '상가업소번호','상호명','지점명','상권업종대분류코드','상권업종중분류코드','상권업종소분류코드','시군구명','도로명주소','경도','위도']
city=[]
missing=Counter()
counts=Counter()
for r in rows:
    counts['전북']+=1
    if not r[14].startswith('전주시'): continue
    counts['전주']+=1
    if r[3] not in ('I1','I2'):continue
    counts[r[4]]+=1
    if not all(r[i].strip() for i in (0,1,31,37,38)):
        missing['incomplete']+=1
        continue
    try:
        lat,lon=float(r[38]),float(r[37])
        assert 33<lat<39 and 124<lon<132
    except (ValueError,AssertionError):
        missing['bad coordinates']+=1
        continue
    group=('카페' if r[7]=='I21201' else '기타음식' if r[3]=='I2' else
           '일반숙박' if r[5]=='I101' else '기타숙박')
    city.append((distance(lat,lon),group,norm(r[1]+r[2]),r))
city.sort()
print(counts,missing,'valid',len(city),'unique IDs',len({r[0] for _,_,_,r in city}))
for radius in (300,500,1000):
    nearby=[x for x in city if x[0]<=radius]
    print(radius,len(nearby),Counter(x[1] for x in nearby))
    print('seed',Counter(x['category'] for x in seed if x['coordinates'] and
        distance(x['coordinates']['lat'],x['coordinates']['lng'])<=radius))
def collisions(keys):
    return sum(1 for n in Counter(keys).values() if n>1)
print('1km duplicate groups: name / name+address / coordinates',
    collisions(x[2] for x in nearby),collisions((x[2],x[3][31]) for x in nearby),
    collisions(tuple(x[3][37:39]) for x in nearby))
for q in ('한국집','베테랑','성미당','가족회관','비빔밥','콩나물국밥','카페','골목비빔밥'):
    hits=[x for x in nearby if norm(q) in x[2]]
    print(q,len(hits),[(x[3][1]+x[3][2],round(x[0]),x[3][31].split('구 ')[-1]) for x in hits[:2]])
score=Counter()
for line in reference.splitlines():
    q,road,num=line.split()
    hits=[x for x in city if x[3][3]=='I2' and norm(q) in x[2]]
    hits.sort(key=lambda x:(x[2]!=norm(q),x[0]))
    match=[i+1 for i,x in enumerate(hits) if x[3][31].split()[-2:]==[road,num]]
    score['name']+=bool(hits)
    score['name+address@5']+=bool(match and match[0]<=5)
    print(q,'candidates',len(hits),'address ranks',match)
print(score)
