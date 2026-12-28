"""Deterministic catalog documentation; no application rows or credentials."""
import json
import sys
from pathlib import Path
from html import escape

out = Path(sys.argv[1])
s = json.loads((out / 'snapshot.json').read_text())
lines = ['# PostgreSQL catalog snapshot', '', 'Generated from disposable PostgreSQL 17/PostGIS and Flyway. Do not edit.', '']
for t in s['tables']:
    name = t['table_schema'] + '.' + t['table_name']
    lines += ['## ' + name, '', '| Column | Type | Nullable | Default |', '|---|---|---|---|']
    for c in s['columns']:
        if (c['table_schema'], c['table_name']) == (t['table_schema'], t['table_name']):
            default = str(c['column_default'] or '').replace('|', '\\|').replace('\n', ' ')
            lines += [f"| {c['column_name']} | {c['data_type']} ({c['udt_name']}) | {c['is_nullable']} | {default} |"]
    lines += ['']
    for c in s['constraints']:
        if c['schema_name']+'.'+c['table_name'] == name:
            lines += [f"- `{c['name']}` ({c['kind']}): `{c['definition']}`"]
    for i in s['indexes']:
        if i['schemaname']+'.'+i['tablename'] == name:
            lines += [f"- Index `{i['indexname']}`: `{i['indexdef']}`"]
    lines += ['']
for section in ['views', 'enums', 'extensions']:
    lines += ['## ' + section, '', '```json', json.dumps(s[section], ensure_ascii=False, indent=2, sort_keys=True), '```', '']
(out / 'schema.md').write_text('\n'.join(lines))
# Domain diagrams expose actual FK relations, with endpoints and definitions in readable text.
def domain(name):
    if name.startswith(('planner_', 'diary_', 'trip_')): return 'planner'
    for d in ['identity','catalog','journey','community','operations','audio','map','stamp','k_content','discovery','insights']:
        if name.startswith(d+'_'): return d
    return 'other'
for scope in ['service'] + sorted({domain(t['table_name']) for t in s['tables']}):
    tables = [t for t in s['tables'] if scope == 'service' or domain(t['table_name']) == scope]
    names = {t['table_schema']+'.'+t['table_name'] for t in tables}
    edges = [c for c in s['constraints'] if c['kind']=='f' and c['schema_name']+'.'+c['table_name'] in names]
    related = sorted(names | {c['referenced_table'] for c in edges})
    positions = {name:(20+(i%3)*520,70+(i//3)*320) for i,name in enumerate(related)}
    height = 100+((len(related)+2)//3)*320
    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="1580" height="{height}" role="img" aria-label="{scope} ERD">', '<defs><marker id="arrow" markerWidth="8" markerHeight="8" refX="8" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8" fill="#536878"/></marker></defs>', '<rect width="100%" height="100%" fill="white"/>',f'<text x="20" y="30" font-size="22">{scope}: actual tables and FK relations</text>']
    for c in edges:
        src=c['schema_name']+'.'+c['table_name']; dst=c['referenced_table']
        x,y=positions[src]; xx,yy=positions[dst]
        svg += [f'<path d="M{x+240},{y+250} L{xx+240},{yy}" fill="none" stroke="#536878" marker-end="url(#arrow)"><title>{escape(c["definition"])}</title></path>']
    for name,(x,y) in positions.items():
        cols=[c for c in s['columns'] if c['table_schema']+'.'+c['table_name']==name]
        svg += [f'<rect x="{x}" y="{y}" width="490" height="250" rx="6" fill="#f5f7fa" stroke="#888"/>',f'<text x="{x+10}" y="{y+22}" font-size="14">{escape(name)}</text>']
        for i,c in enumerate(cols[:9]):
            svg += [f'<text x="{x+10}" y="{y+45+i*20}" font-size="13">{escape(c["column_name"]+" : "+c["udt_name"])}</text>']
        if len(cols)>9: svg += [f'<text x="{x+10}" y="{y+235}" font-size="13">+ {len(cols)-9} columns — see schema.md</text>']
    svg += ['</svg>']
    (out/(scope+'-erd.svg')).write_text('\n'.join(svg)+'\n')
# Preserve every legacy relationship declaration verbatim beside parity evidence.
import re
legacy_root = Path(__file__).resolve().parents[2] / 'docs/database'
actual = {t['table_schema']+'.'+t['table_name'] for t in s['tables']}
parity=[]
relationships=[]
for p in sorted(legacy_root.rglob('*.dbml')):
    content=p.read_text()
    for name in re.findall(r'^Table\s+([^\s{]+)', content, re.M):
        name=name.strip('"')
        canonical=name if '.' in name else 'onmaru.'+name
        block = re.search(r'^Table\s+' + re.escape(name) + r'[^\n]*\{(.*?)^}', content, re.M | re.S)
        logical_columns = {}
        if block:
            for line in block.group(1).splitlines():
                if line.strip().startswith(('Indexes', 'Note:')): break
                match = re.match(r'^  ([a-z_][a-z0-9_]*)\s+([a-zA-Z_][a-zA-Z_0-9]*(?:\([^)]*\))?)', line)
                if match: logical_columns[match[1]] = match[2]
        actual_columns = {c['column_name']:c['udt_name'] for c in s['columns'] if c['table_schema']+'.'+c['table_name']==canonical}
        parity.append({'source':str(p.relative_to(legacy_root)), 'logicalTable':name,'actualTable':canonical,'present':canonical in actual,
                       'logicalColumnTypes':logical_columns, 'actualColumnTypes':actual_columns,
                       'logicalOnlyColumns':sorted(logical_columns.keys()-actual_columns.keys()),
                       'actualOnlyColumns':sorted(actual_columns.keys()-logical_columns.keys())})
    for line in content.splitlines():
        if re.match(r'\s*Ref\b',line) or '[ref:' in line or re.search(r'\bref\s*:',line):
            relationships.append({'source':str(p.relative_to(legacy_root)),'definition':line.strip()})
(out/'legacy-parity.json').write_text(json.dumps({'tables':parity,'preservedLogicalRelationships':relationships},ensure_ascii=False,indent=2,sort_keys=True)+'\n')
