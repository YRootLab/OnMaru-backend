"""Derive focused DBML and vector diagrams from the Flyway documentation snapshot."""
import json
import re
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[2]
db = root / 'docs/database'
snapshot = json.loads((db/'generated/snapshot.json').read_text())
tables = {}
for c in snapshot['columns']:
    name = c['table_name']
    if c['table_schema']=='onmaru' and name.startswith(('map_room','stamp_','trip_','planner_','diary_')):
        tables.setdefault(name, {})[c['column_name']] = c
keys = {name: [] for name in tables}
refs = []
outside = {}
for c in snapshot['constraints']:
    t = c['table_name']
    if t not in tables or c['schema_name']!='onmaru':
        continue
    parts = re.findall(r'\(([^()]+)\)',c['definition'])
    if c['kind'] in ('p','u'):
        keys[t].append((parts[0], 'pk' if c['kind']=='p' else 'unique'))
    if c['kind']=='f':
        other = c['referenced_table'].split('.')[-1]
        refs.append((t,parts[0],other,parts[1]))
        if other not in tables:
            outside.setdefault(other,set()).update(parts[1].split(', '))
columns={(c['table_name'],c['column_name']): c for c in snapshot['columns'] if c['table_schema']=='onmaru'}
model=['// V080 · physical keys. External tables show only referenced columns. CHECKs and partial indexes: generated/schema.md']
def fields(x):
    return '('+x+')' if ',' in x else x
for table in sorted(set(tables)|set(outside)):
    model.append('Table '+table+' {')
    for col in tables.get(table) or sorted(outside[table]):
        row=columns[table,col]
        typ={'_text':'text[]','_uuid':'uuid[]'}.get(row['udt_name'],row['udt_name'])
        model.append(f'  {col} {typ}'+(' [not null]' if row['is_nullable']=='NO' else ''))
    if keys.get(table):
        model+=['  indexes {']+[f'    ({k}) [{kind}]' for k,kind in keys[table]]+['  }']
    model+=['}','']
model.extend(f'Ref: {t}.{fields(a)} > {other}.{fields(b)}' for t,a,other,b in refs)
(db/'planner-stamp.dbml').write_text('\n'.join(model)+'\n')
print(len(tables),len(refs),len(outside))
for family in ['planner','stamp','integrated']:
    selected={n for n in tables if (family=='stamp')==n.startswith('stamp_')}
    if family=='integrated':
        selected=set('trip_plans trip_stops trip_exports trip_export_versions diary_jobs stamp_activity_days stamp_check_ins stamp_listening stamp_reward_claims stamp_reward_definitions stamp_reward_equipment'.split())
    dot=['digraph DB { graph [bgcolor="white",rankdir=TB,nodesep=.45,ranksep=.75,pad=.4,fontname="Helvetica",label="ONMARU    /    '+family.upper()+'    /    V080     •     solid  FK      dashed  activity input      dotted  application lookup",labelloc=t,fontsize=20] node [shape=plain,fontname="Helvetica"] edge [color="#74928B",arrowsize=.65,fontname="Helvetica",fontsize=10]']
    for t in sorted(selected):
        color='#21675C' if t.startswith(('trip','map')) else '#935328' if t.startswith('stamp') else '#3C528C'
        body=f'<TR><TD COLSPAN="2" BGCOLOR="{color}"><FONT COLOR="white"><B>{t}</B></FONT></TD></TR>'
        for k,c in tables[t].items():
            mark=' '.join(tag.upper() for cols,tag in keys[t] if k in cols.split(', '))
            if any(n==t and k in cols.split(', ') for n,cols,_,_ in refs): mark+=' FK'
            body+=f'<TR><TD ALIGN="LEFT">{k}</TD><TD ALIGN="LEFT"><FONT COLOR="{color}" POINT-SIZE="11">{mark} {c["udt_name"]}</FONT></TD></TR>'
        dot.append(f'{t} [label=<<TABLE CELLBORDER="0" BORDER="1" COLOR="{color}" CELLSPACING="0" CELLPADDING="4">{body}</TABLE>>]')
    for t,a,other,b in refs:
        if t in selected and other in selected:
            dot.append(f'{other} -> {t} [label="{a}"]')
    if family=='integrated':
        dot.extend(['community_visit_reviews [label="community_visit_reviews"]','trip_plans -> trip_exports [style=dotted,label="source_plan_id"]','stamp_activity_days -> stamp_reward_claims [style=dotted,label="member + days threshold"]'])
        for t,label in [('trip_export_versions','v1 + stop'),('diary_jobs','first success'),('stamp_check_ins','insert'),('community_visit_reviews','published insert'),('stamp_listening','90% JDBC')]:
            dot.append(f'{t} -> stamp_activity_days [style=dashed,color="#B47634",label="{label}"]')
    dot.append('}')
    dest=db/'azimutt/exports'/('onmaru-'+family+'-v080.pdf')
    subprocess.run(['dot','-Tpdf','-o',str(dest)],input='\n'.join(dot),text=True,check=True)
