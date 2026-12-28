"""Loopback-only integration probe. Public records only, never connect to a planner room."""
import json
import math
import sqlite3
import sys
import uuid
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from national_catalog import normalize

BASE = '/api/v1/planner/places/'
TYPES = {'HANOK', 'STAY', 'FOOD', 'CAFE'}


def revision(row):
    # The probe uses one immutable release per provider/day. Production uses a published UUID.
    return str(uuid.uuid5(uuid.NAMESPACE_URL, 'onmaru-probe/'+row['provider']+'/'+row['dataAsOf']))


def distance(lat, lng, x, y):
    a, b, c, d = map(math.radians, (lat, lng, x, y))
    h = math.sin((a-c)/2)**2 + math.cos(a)*math.cos(c)*math.sin((b-d)/2)**2
    return 12742000 * math.asin(min(1, math.sqrt(h)))


def require(ok):
    if not ok:
        raise ValueError('INVALID_QUERY')


def region(code):
    require(isinstance(code,str) and 0 < len(code) <= 32 and not any(c.isspace() for c in code))
    return code


def coverage(db, code):
    sql = 'SELECT DISTINCT category,provider,dataAsOf FROM places WHERE regionCode=? ORDER BY category'
    return {'regionCode':region(code), 'items':[dict(row) for row in db.execute(sql,(code,))]}


def search(db, body, *, use_rtree=False):
    require(isinstance(body,dict) and set(body) <= {'page','category','query','scope'})
    page, cat = body.get('page'), body.get('category','ALL')
    require(type(page) is int and 1 <= page <= 3 and isinstance(cat,str) and cat in TYPES | {'ALL'})
    scope, raw = body.get('scope',{}), body.get('query','')
    require(isinstance(scope,dict) and isinstance(raw,str) and ('scope' not in body or scope))
    require('query' not in body or 1 <= len(raw.strip()) <= 80)
    term = normalize(raw)
    require((term or scope) and ('query' not in body or term))
    filters, args = [], {}
    dist = 'NULL'
    supported = TYPES
    if scope.get('type') == 'NEARBY':
        require(set(scope) == {'type','lat','lng','radiusM'})
        x,y,r = scope['lat'],scope['lng'],scope['radiusM']
        require(type(x) in (float,int) and type(y) in (float,int) and -90<=x<=90 and -180<=y<=180)
        require(type(r) is int and r in (300,500,1000))
        # Bounding box for Korean latitudes, then check exact distance before rounding.
        dist = 'meters(:x,:y,lat,lng)'
        args.update(x=x,y=y,r=r)
        filters.extend(['lat BETWEEN :x-:r/110000.0 AND :x+:r/110000.0',
                        'lng BETWEEN :y-:r/85000.0 AND :y+:r/85000.0', dist+'<=:r'])
        if use_rtree and db.execute("SELECT 1 FROM sqlite_master WHERE name='nearby_idx'").fetchone():
            filters = ["""rowid IN (SELECT id FROM nearby_idx WHERE maxlat>=:x-:r/110000.0
                AND minlat<=:x+:r/110000.0 AND maxlng>=:y-:r/85000.0 AND minlng<=:y+:r/85000.0)""",
                dist+'<=:r']
        # A sparse radius is not proof that the category is unsupported.
        # Do not claim full geographic coverage without a boundary dataset.
        supported = set()
    elif scope:
        require(set(scope)=={'type','regionCode'} and scope['type']=='REGION')
        args['region'] = region(scope['regionCode'])
        supported = {r['category'] for r in coverage(db,args['region'])['items']}
        filters.append('regionCode=:region')
    wanted = TYPES if cat=='ALL' else {cat}
    status = 'FULL' if wanted <= supported else 'PARTIAL' if wanted & supported else 'UNSUPPORTED'
    if scope.get('type') == 'NEARBY':
        status = 'PARTIAL'
    if cat!='ALL':
        filters.append('+category=:cat' if filters and filters[0].startswith('rowid IN') else 'category=:cat')
        args['cat']=cat
    if term:
        tokens = [normalize(t) for t in raw.split() if normalize(t)]
        kinds = {'카페':'CAFE', '음식점':'FOOD', '식당':'FOOD', '숙소':'STAY', '한옥':'HANOK'}
        for i, token in enumerate(dict.fromkeys(tokens)):
            if token in kinds and len(tokens)>1:
                filters.append('category=:kind'+str(i))
                args['kind'+str(i)] = kinds[token]
                continue
            param = 'q'+str(i)
            args[param] = token
            if len(token)>=3 and not scope:
                filters.append(f'rowid IN (SELECT rowid FROM words WHERE words MATCH :{param})')
            filters.append(f'instr(terms,:{param})>0')
    args['start']=(page-1)*10
    order = 'distanceM,' if dist!='NULL' else ''
    if term:
        args['exact']=raw.strip()
        order += "(name=:exact) DESC, (industryLabel='HISTORIC_SITE') DESC, length(name),"
    sql = """SELECT placeId,name,address,category,lat,lng,regionCode,provider,dataAsOf,
             districtName,branchName,industryLabel,"""+dist+' AS distanceM FROM places WHERE '
    rows = [dict(v) for v in db.execute(sql+' AND '.join(filters)+' ORDER BY '+order+
                                       ' (category=\'HANOK\') DESC,placeId LIMIT 11 OFFSET :start',args)]
    for v in rows:
        v['catalogRevisionId'] = revision(v)
        if v['distanceM'] is not None:
            v['distanceM']=round(v['distanceM'])
    return dict(source='ONMARU',coverage=status,items=rows[:10],hasMore=len(rows)>10 and page<3)


class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args):
        pass

    def reply(self,status,data):
        out=json.dumps(data,ensure_ascii=False,allow_nan=False).encode()
        self.send_response(status)
        self.send_header('Content-Type','application/json; charset=utf-8')
        self.send_header('Content-Length',str(len(out)))
        self.send_header('Cache-Control','private, no-store')
        self.end_headers()
        self.wfile.write(out)

    def handle_query(self):
        try:
            url=urlsplit(self.path)
            if self.command=='GET' and url.path==BASE+'overview':
                q=parse_qs(url.query,keep_blank_values=True)
                require(set(q) <= {'level','category'} and q.get('level') in (['3'],['4']))
                cat=q.get('category',['ALL'])
                require(len(cat)==1 and cat[0] in TYPES | {'ALL'})
                db=self.server.db
                if not db.execute("SELECT 1 FROM sqlite_master WHERE name='overview'").fetchone():
                    return self.reply(503,dict(code='INDEX_UNAVAILABLE'))
                rows=db.execute("""SELECT id,lat,lng,sum(total) AS count FROM overview
                    WHERE level=? AND (?='ALL' OR category=?) GROUP BY id,lat,lng ORDER BY id""",
                    (int(q['level'][0]),cat[0],cat[0]))
                return self.reply(200,dict(level=int(q['level'][0]),cells=list(map(dict,rows))))
            if self.command=='GET' and url.path==BASE+'coverage':
                q=parse_qs(url.query)
                require(list(q)==['regionCode'] and len(q['regionCode'])==1)
                return self.reply(200,coverage(self.server.db,q['regionCode'][0]))
            if self.command=='POST' and url.path==BASE+'catalog/search' and not url.query:
                n=int(self.headers.get('Content-Length','0'))
                require(0<n<=4096 and self.headers.get_content_type()=='application/json')
                return self.reply(200,search(self.server.db,json.loads(self.rfile.read(n))))
            self.reply(404,{})
        except (ValueError, RecursionError):
            self.reply(400,dict(code='INVALID_QUERY',requestId=str(uuid.uuid4())))

    do_GET=do_POST=handle_query


def server(dbfile,port):
    http=HTTPServer(('127.0.0.1',port),Handler)
    http.db=sqlite3.connect(Path(dbfile).resolve().as_uri()+'?mode=ro',uri=True,check_same_thread=False)
    http.db.row_factory=sqlite3.Row
    http.db.create_function('meters',4,distance,deterministic=True)
    return http


if __name__=='__main__':
    with server(sys.argv[1],int(sys.argv[2])) as http:
        print('http://127.0.0.1:'+str(http.server_port)+BASE,flush=True)
        http.serve_forever()
