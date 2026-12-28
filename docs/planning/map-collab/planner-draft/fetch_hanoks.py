"""Read the public OnMaru catalog, one page at a time. No member session."""
import datetime
import json
import sys
import time
import urllib.parse
import subprocess
from pathlib import Path

url = 'https://api.onmaru.site/api/v1/hanoks?'
params = {'limit': 50}
items = {}
for page in range(100):
    data = json.loads(subprocess.check_output(['curl','-fsS','--max-time','12',url + urllib.parse.urlencode(params)]))
    for t in data['items']:
        if t['placeId'] in items:
            raise ValueError('Repeated place ID. Check cursor and snapshot.')
        items[t['placeId']] = {k: t[k] for k in ('placeId','name','coordinates','category','address')}
    if not data['hasMore']:
        break
    params['cursor'] = data['nextCursor']
    time.sleep(.25)
if len(items) != data['totalCount'] or not items:
    raise ValueError('Incomplete snapshot')
Path(sys.argv[1]).write_text(json.dumps({'date': str(datetime.date.today()), 'items': list(items.values())}, ensure_ascii=False))
print(len(items))
