"""Exercise real loopback HTTP requests with the imported nationwide snapshot."""
import json
import sys
import threading
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError

import jsonschema
from national_search import BASE, server

contract = json.loads(Path('docs/domains/journey/features/realtime-planner/contracts/planner-room.openapi.json').read_text())
validators = {k:jsonschema.Draft202012Validator({'components':contract['components'],
              '$ref':'#/components/schemas/'+k},format_checker=jsonschema.FormatChecker())
              for k in ('RegionCoverage','CatalogPage','SearchFailure')}
http = server(sys.argv[1],0)
threading.Thread(target=http.serve_forever,daemon=True).start()
root = 'http://127.0.0.1:'+str(http.server_port)+BASE
calls = 0


def send(body, expected=200):
    global calls
    calls += 1
    if isinstance(body,str):
        req = Request(root+'coverage?regionCode='+body)
    else:
        req = Request(root+'catalog/search',json.dumps(body).encode(),{'Content-Type':'application/json'})
    try:
        response = urlopen(req,timeout=8)
    except HTTPError as ex:
        response = ex
    with response:
        assert response.status == expected, (body,response.status)
        assert 'no-store' in response.headers.get('Cache-Control','')
        result=json.load(response)
    validators['SearchFailure' if expected==400 else 'RegionCoverage' if isinstance(body,str)
               else 'CatalogPage'].validate(result)
    return result


try:
    regions = list(http.db.execute('SELECT * FROM regions ORDER BY code'))
    seen = set()
    for code,province,district in regions:
        cats={r['category'] for r in send(code)['items']}
        assert {'FOOD','CAFE','STAY'}<=cats, (code,cats)
        rows=send(dict(page=1,scope=dict(type='REGION',regionCode=code)))['items']
        assert rows and all(t['regionCode']==code for t in rows)
        seen.add(province)
    print(len(regions),'district codes',len(seen),'province labels')
    send({'page':1},400)
    send({'page':1,'query':'경주','category':'MENU'},400)
    send({'page':4,'query':'서울'},400)
    assert not send({'page':1,'scope':{'type':'REGION','regionCode':'unknown'}})['items']
    result={}
    for term in ['북촌한옥마을','강릉 선교장','소이한옥','연월한옥','송도 한옥마을','전주 한옥마을','양금석가옥']:
        anchor=send(dict(page=1,category='HANOK',query=term))['items'][0]
        scope=dict(type='NEARBY',lat=anchor['lat'],lng=anchor['lng'],radiusM=500)
        result[term]={'anchor':anchor}
        for category in ['FOOD','CAFE','STAY']:
            rows=[]
            for page in range(1,4):
                response=send(dict(page=page,category=category,scope=scope))
                rows+=response['items']
                if not response['hasMore']:
                    break
            assert all(t['category']==category and t['distanceM']<=500 for t in rows)
            assert len({t['placeId'] for t in rows})==len(rows)
            assert rows==sorted(rows,key=lambda t:t['distanceM'])
            result[term][category]=rows
        print(anchor['name'],[(k,rows[0]['name'],rows[0]['distanceM']) if rows else (k,0)
              for k,rows in list(result[term].items())[1:]])
    coast = result['양금석가옥']
    if not coast['CAFE']:
        a = coast['anchor']
        coast['wider'] = send(dict(page=1,category='CAFE',scope=dict(type='NEARBY',
             lat=a['lat'],lng=a['lng'],radiusM=1000)))['items']
        assert all(500 < t['distanceM'] <= 1000 for t in coast['wider'])
    jeonju=result['전주 한옥마을']['anchor']
    for radius in (300,500,1000):
        found=send(dict(query='한국집',category='FOOD',page=1,scope=dict(type='NEARBY',
                   lat=jeonju['lat'],lng=jeonju['lng'],radiusM=radius)))['items']
        assert bool(found)==(radius==1000),found
    for city in ('서울','광주','제주','부산','경주','대전','속초'):
        assert send(dict(query=city,page=1,category='FOOD'))['items']
    for q, expected, city in [('서울 종로구 카페','CAFE','서울특별시 종로구'),
                              ('강릉 숙소','STAY','강릉시'),('경주 한옥','HANOK','경주시')]:
        rows=send(dict(query=q,page=1))['items']
        assert rows and all(t['category']==expected and city in t['address'] for t in rows),q
    print(calls,'HTTP requests passed')
    Path(sys.argv[2]).write_text(json.dumps(result,ensure_ascii=False,indent=2))
finally:
    http.shutdown()
    http.server_close()
    http.db.close()
