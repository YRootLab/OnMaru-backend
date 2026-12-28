"""Build a local, read-only planner search index from a SEMAS archive and OnMaru's TourAPI snapshot."""
import csv
import io
import json
import re
import sqlite3
import sys
import unicodedata
import zipfile
from collections import Counter
from pathlib import Path


def normalize(text):
    return re.sub(r'[\W_]+', '', unicodedata.normalize('NFKC', text).lower())


def build(archive, snapshot, dest):
    tmp = dest.with_suffix('.building')
    if tmp.exists():
        raise FileExistsError(tmp)
    db = sqlite3.connect(tmp)
    db.executescript("""
    CREATE TABLE places(placeId TEXT NOT NULL, name TEXT, address TEXT, category TEXT,
        regionCode TEXT, lat REAL, lng REAL, provider TEXT, dataAsOf TEXT,
        branchName TEXT, industryLabel TEXT, districtName TEXT, terms TEXT);
    CREATE TABLE regions(code TEXT PRIMARY KEY, province TEXT, district TEXT);
    """)
    regions = {}
    counts = Counter()
    with zipfile.ZipFile(archive) as z:
        for name in sorted(z.namelist()):
            if not name.endswith('.csv'):
                continue
            if not name.endswith('_202609.csv'):
                raise ValueError('Review schema and snapshot date before updating')
            with z.open(name) as f:
                rows = csv.reader(io.TextIOWrapper(f, encoding='utf-8-sig'))
                header = next(rows)
                if [header[i] for i in (0, 1, 7, 12, 13, 14, 31, 37, 38)] != [
                    '상가업소번호','상호명','상권업종소분류코드','시도명','시군구코드','시군구명','도로명주소','경도','위도']:
                    raise ValueError(header)
                for r in rows:
                    if r[3] == 'I2':
                        cat = 'CAFE' if r[7] == 'I21201' else 'FOOD'
                    elif r[5] == 'I101':
                        cat = 'STAY'
                    else:
                        continue
                    try:
                        lat, lng = float(r[38]), float(r[37])
                    except ValueError:
                        counts['invalid'] += 1
                        continue
                    if not (32 < lat < 39 and 124 < lng < 132 and all(r[i].strip() for i in (0,1,12,13,31))
                            and re.fullmatch('[A-Za-z0-9]+',r[0])):
                        counts['invalid'] += 1
                        continue
                    code = 'kr-' + r[13]
                    regions[code] = (r[12],r[14])
                    branch = r[2].strip() or None
                    db.execute('INSERT INTO places VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)',
                               ('p-semas-'+r[0].lower(),r[1],r[31],cat,code,lat,lng,'SEMAS',
                                '2026-09-30',branch,r[8] or None,r[14] or None,
                                normalize(' '.join([r[1],r[2],r[31],r[8]]))))
                    counts[cat] += 1
            print(name, counts, flush=True)
    if len({v[0] for v in regions.values()}) < 16:
        raise ValueError('Incomplete national archive')
    db.executemany('INSERT INTO regions VALUES(?,?,?)', [(k,*v) for k,v in regions.items()])
    live = json.loads(Path(snapshot).read_text())
    seed = live['items']
    for t in seed:
        if not t.get('coordinates') or not (t['category'].startswith('HANOK') or
                (t['category'] == 'HISTORIC_SITE' and '한옥' in t['name'])):
            continue
        addr = ' '.join(t['address'].split())
        addr = re.sub('^경기 ', '경기도 ', addr)
        addr = re.sub('^전남광주 ', '전남광주통합특별시 ', addr)
        codes = [c for c,(prov,dist) in regions.items() if (addr+' ').startswith(prov+' '+(dist+' ' if prov != dist else ''))]
        if len(codes) != 1:
            counts['unmatchedHanok'] += 1
            continue
        c = codes[0]
        db.execute('INSERT INTO places VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)',
                   (t['placeId'],t['name'],addr,'HANOK',c,t['coordinates']['lat'],t['coordinates']['lng'],
                    'ONMARU',live['date'],None,t['category'],regions[c][1] or None,normalize(t['name']+addr)))
        counts['HANOK'] += 1
    db.executescript("""
    CREATE UNIQUE INDEX place_key ON places(placeId);
    CREATE INDEX geo ON places(lat,lng);
    CREATE INDEX region ON places(regionCode,category,provider,dataAsOf);
    CREATE INDEX by_category ON places(category);
    CREATE VIRTUAL TABLE words USING fts5(terms, content='places', tokenize='trigram');
    INSERT INTO words(words) VALUES('rebuild');
    ANALYZE;
    """)
    print(counts, len(regions))
    db.close()
    tmp.replace(dest)


if __name__ == '__main__':
    build(sys.argv[1], sys.argv[2], Path(sys.argv[3]))
