"""Local HTTP only. 4 workers, 120 requests with response assertions."""
import json
from concurrent.futures import ThreadPoolExecutor
from http.client import HTTPConnection
from time import perf_counter
from collections import defaultdict

def request(i):
    c=HTTPConnection('127.0.0.1',18109,timeout=10)
    start=perf_counter()
    try:
        level=(3,4,None)[i%3]
        base='/api/v1/planner/places/'
        if level:
            c.request('GET',base+'overview?level='+str(level))
        else:
            body=dict(page=1,category='ALL',scope=dict(type='NEARBY',lat=35.81,lng=127.15,radiusM=500))
            c.request('POST',base+'catalog/search',json.dumps(body),{'Content-Type':'application/json'})
        r=c.getresponse()
        data=json.loads(r.read())
        assert r.status==200
        if level:
            assert sum(x['count'] for x in data['cells'])==893199
        else:
            assert len(data['items'])==10 and all(i['distanceM']<=500 for i in data['items'])
        return level,(perf_counter()-start)*1000
    finally:
        c.close()

if __name__=='__main__':
    times=defaultdict(list)
    with ThreadPoolExecutor(4) as pool:
        for level,t in pool.map(request,range(120)):
            times[level].append(t)
    for k,v in times.items():
        print(k,len(v),sorted(v)[19],sorted(v)[37])
