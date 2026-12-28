import sys
from time import perf_counter
from national_search import server, search

a,b=[server(path,0) for path in sys.argv[1:]]
times=[[],[]]
for i in range(180):
    x,y=[(37.57,126.98),(35.81,127.15),(35.16,129.16),(33.5,126.52)][i%4]
    body=dict(page=1+i//12%3,category=['ALL','CAFE','FOOD','STAY','HANOK'][i//3%5],
              scope=dict(type='NEARBY',lat=x,lng=y,radiusM=[300,500,1000][i%3]))
    result=[]
    for j in (i%2,1-i%2):
        start=perf_counter()
        result.append(search((a,b)[j].db,body,use_rtree=bool(j)))
        times[j].append((perf_counter()-start)*1000)
    assert result[0]==result[1],body
for t in times:
    print("n p50 p95",len(t),sorted(t)[89],sorted(t)[170])
