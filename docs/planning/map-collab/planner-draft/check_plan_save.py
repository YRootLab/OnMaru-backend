"""Save only actual search responses. A new output directory prevents overwriting prior plans."""
import json
import sys
import threading
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from national_plan import open_plan, uid, ROOT, schema

folder=Path(sys.argv[2])
folder.mkdir(parents=True,exist_ok=False)
file=folder/'trip.db'


@contextmanager
def running():
    with open_plan(sys.argv[1],file,0) as http:
        thread=threading.Thread(target=http.serve_forever,daemon=True)
        thread.start()
        try:
            yield http
        finally:
            http.shutdown()
            thread.join()
            http.db.close()
            http.store.close()


def request(route, body=None, expected=200, token=None):
    req=Request('http://127.0.0.1:'+str(http.server_port)+ROOT+route,
                None if body is None else json.dumps(body).encode(),
                {'Content-Type':'application/json','X-CSRF-TOKEN':http.token if token is None else token})
    try:
        res=urlopen(req,timeout=10)
    except HTTPError as error:
        res=error
    with res:
        data=json.load(res)
        assert res.status in (expected if isinstance(expected,tuple) else [expected]), (res.status,data)
        if res.status>=400:
            schema('Error').validate(data)
            return data['code']
        if 'items' in data:
            schema('CatalogPage').validate(data)
            return data['items']
        return data['data']


def command(item, current, index=0):
    day=current['days'][index]
    prev=day['stops'][-1]['stopId'] if day['stops'] else None
    op=dict(type='addVisit',clientId=uid(),place={k:item[k] for k in ('placeId','catalogRevisionId')},
            toDayId=day['dayId'],anchor=dict(afterStopId=prev,beforeStopId=None),
            incomingLeg=dict(mode='WALK',travelMin=None) if prev else None,outgoingLeg=None,
            stayMin=40,fixedStartMin=None,costKrw=None,memo=None)
    return dict(opId=uid(),baseRevision=current['meta']['planRevision'],expectedMetaVersion=1,
                expectedDayVersions={day['dayId']:day['dayVersion']},operations=[op],leaseProofs=[])


with running() as http:
    find='planner/places/catalog/search'
    a=request(find,dict(query='소이한옥',category='HANOK',page=1))[0]
    def near(cat):
        matches=request(find,dict(category=cat,page=1,scope=dict(type='NEARBY',
            lat=a['lat'],lng=a['lng'],radiusM=500)))
        return next(item for item in matches if item['name'] != a['name'])
    cafe, food, lodging = map(near,['CAFE','FOOD','STAY'])
    create=dict(opId=uid(),title='경주 산책',startDate='2027-01-16',endDate='2027-01-29',timeZone='Asia/Seoul')
    url='map-rooms/'+http.room+'/trip-plans'
    ref=request(url,create,201)
    assert ref==request(url,create,201)
    path='trip-plans/'+ref['planId']
    save=path+'/commands'
    assert request(path,expected=403,token='')=='FORBIDDEN'
    original=request(path)
    assert len(request(path+'?cursor='+original['nextCursor'])['days'])==7
    first=command(a,original)
    request(save,first)
    doc=request(path)
    second=command(cafe,doc)
    assert len(request(path+'/preview',second)['days'][0]['visits'])==2
    assert request(path)==doc
    for field, value, status, reason in [
        ('catalogRevisionId',uid(),409,'PLACE_CHANGED'),('placeId','p-ext-123',400,'INVALID_REQUEST'),
        ('name','수정',400,'INVALID_REQUEST'),('placeId','p-missing',422,'PLACE_UNAVAILABLE'),
        ('catalogRevisionId',None,422,'CATALOG_VERSION_REQUIRED')]:
        bad=command(cafe,doc)
        place=bad['operations'][0]['place']
        if value is None:
            del place[field]
        else:
            place[field]=value
        assert request(save,bad,status)==reason
    late=command(food,doc)
    late['operations'][0]['fixedStartMin']=1439
    assert request(save,late,422)=='TIME_CONFLICT'
    assert request(path)==doc
    receipt=request(save,second)
    assert receipt==request(save,second)
    assert request(save,dict(command(food,doc),opId=second['opId']),409)=='OP_ID_REUSED'
    assert request(save,command(food,doc),409)=='VERSION_CONFLICT'
    doc=request(path)
    assert doc['days'][0]['stops'][1]['stopId']==receipt['createdStops'][0]['stopId']
    assert doc['days'][0]['totals']['unknownLegCount']==1
    with ThreadPoolExecutor(2) as pool:
        results=list(pool.map(lambda cmd:request(save,cmd,(200,409)),[command(food,doc),command(food,doc)]))
    assert results.count('VERSION_CONFLICT')==1
    request(save,command(lodging,request(path),1))
    final=request(path)
    assert final['meta']['planRevision']==5
    assert [s['placeId'] for d in final['days'] for s in d['stops']]==[r['placeId'] for r in (a,cafe,food,lodging)]
with running() as http:
    assert request(save,second)==receipt
    assert request(path)==final
    assert http.store.execute('SELECT count(*) FROM events').fetchone()[0]==5
    (folder/'proof.json').write_text(json.dumps(dict(search=cafe,command=second,receipt=receipt,read=final),
                                                ensure_ascii=False,indent=2))
    print('PASS',file,ref['planId'],[s['name'] for d in final['days'] for s in d['stops']])

# Independent manual entry with no photo and no location. Keep the original proof untouched.
with running() as http:
    custom_doc=request(path)
    for kind in ['HANOK','FOOD','CAFE','STAY','SIGHT','OTHER','ALL']:
        cmd=command(cafe,custom_doc,2)
        cmd['operations'][0]['place']={'custom':dict(name='내 장소',kind=kind,point=None)}
        if kind=='ALL':
            assert request(save,cmd,400)=='INVALID_REQUEST'
            break
        request(path+'/preview',cmd)
        request(save,cmd)
        custom_doc=request(path)
        stop=custom_doc['days'][2]['stops'][-1]
        assert stop['kind']==kind and stop['customPlaceId']
        assert all(stop[k] is None for k in ('placeId','catalogSnapshot','point','thumbnailUrl'))
with running() as http:
    assert request(path)==custom_doc
    print('PASS manual entries: 6 types without coordinates or photos, ALL rejected')
