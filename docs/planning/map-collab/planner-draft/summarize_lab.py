"""Print allowlisted test measurements only, excluding fixture credentials."""
import csv
import re
import sys
from xml.etree import ElementTree as ET

def run(xml, samples):
    root = ET.parse(xml).getroot()
    if not root.findall("testcase") or any(root.findall(".//"+tag) for tag in ("failure","error","skipped")):
        raise SystemExit("incomplete or failed run")
    with open(samples, encoding="utf-8") as f:
        rows=list(csv.DictReader(f))
    if not rows or int(rows[-1]["pending"]) or not int(rows[-1]["published"]):
        raise SystemExit("missing samples or pending outbox")
    for line in root.findtext("system-out","").splitlines():
        if re.match(r"^(SEARCH |SOAK seconds=|CONTENTION waiting=|MULTI |FANOUT |REMOTE CURSOR n=|HTTP mixed requests|UNIQUE writes|REDIS outbox retry)",line):
            print(line)
    print("samples",len(rows),"last published",rows[-1]["published"],"last pending",rows[-1]["pending"])
    for name in ["waiting","pending","oldest_ms"]:
        print(name,"max",max(float(r[name]) for r in rows))

if __name__=="__main__":
    run(*sys.argv[1:])
