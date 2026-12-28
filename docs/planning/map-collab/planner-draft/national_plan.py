"""Local, single-room append-only HTTP adapter for the planner contract."""
import datetime as dt
import json
import re
import secrets
import sqlite3
import sys
import uuid
from pathlib import Path

from jsonschema import Draft202012Validator, FormatChecker
from national_search import Handler, revision, server
from schedule_replay import project, Late

DOCS = Path(__file__).resolve().parents[3]
SPEC = json.loads((DOCS/'domains/journey/features/realtime-planner/contracts/planner-room.openapi.json').read_text())
ROOT = '/api/v1/'
PALETTE = ['TANGERINE','INDIGO','JADE','PLUM','OCHRE','ROSE','SEA']


def uid():
    return str(uuid.uuid4())


def schema(name):
    return Draft202012Validator({'components':SPEC['components'],
        '$ref':'#/components/schemas/'+name},format_checker=FormatChecker())


class Problem(Exception):
    pass


def check(ok, status=400, code='INVALID_REQUEST'):
    if not ok:
        raise Problem(status, code)


def create(room, body):
    start, end = [dt.date.fromisoformat(body[k]) for k in ('startDate','endDate')]
    n = (end-start).days+1
    check(1 <= n <= 60 and 1 <= len(body['title'].strip()) <= 30,422,'INVALID_PLAN')
    meta = dict(planId=uid(), planRevision=1, metaVersion=1, palette=PALETTE,
                **{k:v for k,v in body.items() if k!='opId'})
    days = []
    for i in range(n):
        day = dict(dayId=uid(), dayVersion=1, date=str(start+dt.timedelta(days=i)), stops=[], legs=[])
        day['totals'] = project(day)['totals']
        days.append(day)
    return dict(meta=meta,roomId=room,roomSeq=0,expiresAt=None,days=days)


def page(doc, anchor):
    days = doc['days']
    pos = next((i for i,d in enumerate(days) if d['dayId']==anchor),None) if anchor else 0
    check(pos is not None,404,'DAY_NOT_FOUND')
    summary = [{k:v for k,v in d.items() if k not in ('legs','stops')} for d in days]
    return dict(doc,summary=summary,days=days[pos:pos+7],
                nextCursor=days[pos+7]['dayId'] if pos+7<len(days) else None)


def append(db, doc, body, preview):
    meta = doc['meta']
    check(len(body['operations'])==1 and not body['leaseProofs'],422,'PROBE_SCOPE')
    op = body['operations'][0]
    check(op['type']=='addVisit',422,'PROBE_SCOPE')
    day = next((d for d in doc['days'] if d['dayId']==op['toDayId']),None)
    check(day and body['baseRevision']==meta['planRevision'] and body['expectedMetaVersion']==meta['metaVersion']
          and body['expectedDayVersions']=={day['dayId']:day['dayVersion']},409,'VERSION_CONFLICT')
    stops = day['stops']
    check(sum(len(d['stops']) for d in doc['days'])<300,422,'STOP_LIMIT')
    last = stops[-1]['stopId'] if stops else None
    check(op['anchor']==dict(afterStopId=last,beforeStopId=None),409,'ANCHOR_CHANGED')
    check((op['incomingLeg'] is not None)==bool(last) and op['outgoingLeg'] is None,422,'INVALID_LEG')
    if 'custom' in op['place']:
        custom = op['place']['custom']
        check(custom['name'].strip())
        fields = dict(customPlaceId=uid(),placeId=None,catalogSnapshot=None,**custom)
    else:
        row = db.execute('SELECT * FROM places WHERE placeId=?',(op['place']['placeId'],)).fetchone()
        check(row and row['provider'] in ('ONMARU','SEMAS'),422,'PLACE_UNAVAILABLE')
        version = op['place'].get('catalogRevisionId')
        check(version or row['provider']!='SEMAS',422,'CATALOG_VERSION_REQUIRED')
        check(not version or version==revision(row),409,'PLACE_CHANGED')
        snapshot = dict(provider=row['provider'],catalogRevisionId=revision(row),
                        dataAsOf=row['dataAsOf'],category=row['category'])
        fields = dict(customPlaceId=None,placeId=row['placeId'],name=row['name'],
                      kind=row['category'],catalogSnapshot=snapshot,point=dict(lat=row['lat'],lng=row['lng']))
    key = op['clientId'] if preview else uid()
    if last:
        day['legs'].append(dict(fromStopId=last,toStopId=key,**op['incomingLeg']))
    stops.append(dict(stopId=key,position=len(stops)+1,stopVersion=1,**fields,
        thumbnailUrl=None,memoVersion=int(bool(op['memo'])),
        **{k:op[k] for k in ('stayMin','fixedStartMin','costKrw','memo')}))
    projected = project(day)
    if preview:
        return dict(opId=body['opId'],atRevision=meta['planRevision'],days=[projected])
    for visit, stop in zip(projected['visits'], stops):
        stop.update(arrivalMin=visit['arrivalMin'],departureMin=visit['departureMin'])
    day['totals'] = projected['totals']
    day['dayVersion'] += 1
    meta['planRevision'] += 1
    return dict(opId=body['opId'],planId=meta['planId'],planRevision=meta['planRevision'],
                changedDayIds=[day['dayId']],createdStops=[dict(clientId=op['clientId'],stopId=key)])


def execute(http, target, mode, body):
    db = http.store
    with db:
        db.execute('BEGIN IMMEDIATE')
        scope = ('room/' if mode=='create' else 'plan/')+target
        raw = json.dumps(body,sort_keys=True,ensure_ascii=False)
        if mode!='preview':
            old = db.execute('SELECT request,receipt FROM events WHERE scope=? AND op=?',
                             (scope,body['opId'])).fetchone()
            if old:
                check(raw==old[0],409,'OP_ID_REUSED')
                return json.loads(old[1])
        if mode=='create':
            check(target==http.room,404,'ROOM_NOT_FOUND')
            check(not db.execute('SELECT 1 FROM plans').fetchone(),409,'PLAN_EXISTS')
            doc = create(target,body)
            response = dict(planId=doc['meta']['planId'],roomId=target,planRevision=1)
        else:
            doc = load(db,target)
            response = append(http.db,doc,body,mode=='preview')
            if mode=='preview':
                schema('Preview').validate(response)
                return response
        schema('PlanRef' if mode=='create' else 'Receipt').validate(response)
        meta = doc['meta']
        db.execute('INSERT INTO plans VALUES(?,?) ON CONFLICT(id) DO UPDATE SET doc=excluded.doc',
                   (meta['planId'],json.dumps(doc)))
        db.execute('INSERT INTO events VALUES(?,?,?,?,?,?)',
                   (scope,body['opId'],raw,json.dumps(response),meta['planId'],meta['planRevision']))
        return response


def load(db, target):
    row = db.execute('SELECT doc FROM plans WHERE id=?',(target,)).fetchone()
    check(row,404,'PLAN_NOT_FOUND')
    return json.loads(row[0])


class PlanHandler(Handler):
    def dispatch(self):
        from urllib.parse import urlsplit, parse_qs
        url = urlsplit(self.path)
        if url.path.startswith(ROOT+'planner/places/'):
            return self.handle_query()
        try:
            check(secrets.compare_digest(self.headers.get('X-CSRF-TOKEN','').encode(),
                                         self.server.token.encode()),403,'FORBIDDEN')
            route = url.path[len(ROOT):] if url.path.startswith(ROOT) else ''
            if self.command=='GET':
                match = re.fullmatch(r'trip-plans/([a-f0-9-]+)',route)
                check(match,404,'NOT_FOUND')
                q = parse_qs(url.query,strict_parsing=True,keep_blank_values=True) if url.query else {}
                check(set(q)<={'cursor','anchorDayId'} and len(q)<=1 and all(len(v)==1 and v[0] for v in q.values()))
                result = page(load(self.server.store,match[1]),next(iter(q.values()),[None])[0])
                for day in result['days']:
                    for stop in day['stops']:
                        if stop['placeId'] is None:
                            continue
                        row = self.server.db.execute('SELECT * FROM places WHERE placeId=?',(stop['placeId'],)).fetchone()
                        if row and revision(row)==stop['catalogSnapshot']['catalogRevisionId']:
                            stop.update({k:row[k] for k in ('address','districtName','branchName','industryLabel')})
                schema('Page').validate(result)
                status = 200
            else:
                make = re.fullmatch(r'map-rooms/([a-f0-9-]+)/trip-plans',route)
                edit = re.fullmatch(r'trip-plans/([a-f0-9-]+)/(commands|preview)',route)
                check((make or edit) and not url.query,404,'NOT_FOUND')
                size = int(self.headers.get('Content-Length',0))
                check(0<size<=32768 and self.headers.get_content_type()=='application/json')
                body = json.loads(self.rfile.read(size))
                mode = 'create' if make else edit[2]
                check(schema({'create':'Create','commands':'Command','preview':'PreviewCommand'}[mode]).is_valid(body))
                result = execute(self.server,(make or edit)[1],mode,body)
                status = 201 if make else 200
            return self.reply(status,dict(schemaVersion='1.2',data=result))
        except Problem as error:
            status, code = error.args
        except Late:
            status, code = 422,'TIME_CONFLICT'
        except (ValueError,RecursionError):
            status, code = 400,'INVALID_REQUEST'
        self.reply(status,dict(schemaVersion='1.2',requestId=uid(),code=code,message=code,details={}))

    do_GET=do_POST=dispatch


def open_plan(catalog, store, port):
    if Path(catalog).resolve()==Path(store).resolve():
        raise ValueError('Use a separate schedule file')
    http=server(catalog,port)
    http.RequestHandlerClass=PlanHandler
    http.token=secrets.token_hex(24)
    http.store=sqlite3.connect(store,check_same_thread=False)
    http.store.executescript("""
        CREATE TABLE IF NOT EXISTS room(id TEXT PRIMARY KEY);
        CREATE TABLE IF NOT EXISTS plans(id TEXT PRIMARY KEY,doc TEXT NOT NULL);
        CREATE TABLE IF NOT EXISTS events(scope TEXT,op TEXT,request TEXT,receipt TEXT,
            plan TEXT,revision INTEGER,PRIMARY KEY(scope,op),UNIQUE(plan,revision));
    """)
    with http.store:
        http.store.execute('INSERT INTO room SELECT ? WHERE NOT EXISTS (SELECT 1 FROM room)',(uid(),))
    http.room=http.store.execute('SELECT id FROM room').fetchone()[0]
    return http


if __name__=='__main__':
    with open_plan(sys.argv[1],sys.argv[2],int(sys.argv[3])) as http:
        print('roomId',http.room,'X-CSRF-TOKEN',http.token,flush=True)
        http.serve_forever()
