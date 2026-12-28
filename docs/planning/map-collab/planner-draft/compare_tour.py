"""Compare two independent candidate pools. No cross-provider identity inference."""
import json
import sqlite3
import subprocess
import sys
import time
from pathlib import Path
from urllib.parse import urlencode

from national_search import distance

root = Path(sys.argv[1])
db = sqlite3.connect((root/'national.db').resolve().as_uri()+'?mode=ro', uri=True)
db.create_function('meters',4,distance)
rows = []
for label, sample in json.loads((root/'search-results.json').read_text()).items():
    a = sample['anchor']
    x, y = a['lat'], a['lng']
    for kind, group in [(39,('FOOD','CAFE')), (32,('STAY','STAY'))]:
        ids = set()
        total = None
        for page in range(1, 51):
            params = urlencode(dict(mapX=y,mapY=x,radius=500,contentTypeId=kind,
                                    numOfRows=100,pageNo=page,_type='json'))
            time.sleep(.45)
            raw = subprocess.check_output(['curl','-fsS','--max-time','14','--retry','1',
                  'https://api.onmaru.site/api/tour/locationBasedList2?'+params])
            result = json.loads(raw)['response']
            assert result['header']['resultCode']=='0000', result['header']
            data = result['body']
            if total is None:
                total = int(data['totalCount'])
            assert total == int(data['totalCount'])
            items = (data['items'] or {}).get('item',[])
            for i in items:
                assert int(i['contenttypeid'])==kind
                ids.add(i['contentid'])
            if len(ids)==total:
                break
            assert items
        assert len(ids)==total
        count = db.execute("""select count(*) from places where lat between ? and ? and
            lng between ? and ? and category in (?,?) and meters(?,?,lat,lng)<=500""",
            (x-.005,x+.005,y-.007,y+.007,*group,x,y)).fetchone()[0]
        rows.append(dict(anchor=label,id=a['placeId'],lat=x,lng=y,contentTypeId=kind,
                         tour=total,semas=count))
        print(label,kind,total,count,flush=True)
(root/'comparison.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2))
