"""Derive the planner ERD from the existing Azimutt subset and full regenerated SQL."""
import html
import re
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[3]/'database/azimutt'
source = (root/'onmaru-schema.azimutt-strict.sql').read_text()
subset = root/'onmaru-planner.azimutt-strict.sql'
names = set(re.findall(r'CREATE TABLE "(\w+)"', subset.read_text()))
tables = re.findall(r'CREATE TABLE "(\w+)" \(\n(.*?)\n\);',source,re.S)
edges = re.findall(r'ALTER TABLE "(\w+)" ADD FOREIGN KEY \((.*?)\) REFERENCES "(\w+)" \((.*?)\);',source)
assert names and names <= {k for k,_ in tables}
ddl, refs = [], []
graph = ['digraph planner {','graph [rankdir=LR,bgcolor="#F6F9F8",pad=0.45,nodesep=0.40,ranksep=1.1,'
         'fontname="Helvetica-Bold",fontsize=22,label="ONMARU     /     PLANNER     0.7       •       SEARCH   +   VISITS",'
         'labelloc=t,labeljust=l,fontcolor="#143E38"];','node [shape=plain,fontname="Helvetica",fontsize=11];',
         'edge [arrowsize=0.65,color="#7A9693",penwidth=1.15];']
for k,body in tables:
    if k not in names:
        continue
    ddl.append(f'CREATE TABLE "{k}" (\n{body}\n);')
    color = '#047456' if k=='trip_stops' else '#28577D' if k.startswith(('catalog','planner')) else '#234740'
    lines=[f'<TR><TD BGCOLOR="{color}" ALIGN="LEFT"><FONT COLOR="white" POINT-SIZE="14"><B>{k}</B></FONT></TD></TR>']
    for line in body.splitlines():
        value=html.escape(line.strip().rstrip(',').replace('"',''))
        bg='#CAF2DF' if k=='trip_stops' and value.startswith('catalog_') else 'white'
        lines.append(f'<TR><TD ALIGN="LEFT" BGCOLOR="{bg}">{value}</TD></TR>')
    graph.append(f'{k} [label=<<TABLE BORDER="0" CELLBORDER="0" CELLSPACING="0" CELLPADDING="5">{"".join(lines)}</TABLE>>];')
for child,fields,parent,keys in edges:
    if child in names and parent in names:
        refs.append(f'ALTER TABLE "{child}" ADD FOREIGN KEY ({fields}) REFERENCES "{parent}" ({keys});')
        graph.append(f'{child} -> {parent} [tooltip="{fields.replace(chr(34),"")}"];')
assert len(ddl)==len(names) and len(refs)>=30
subprocess.run(['dot','-Tpdf','-o',root/'exports/onmaru-planner-v07.pdf'],
               input='\n'.join(graph+['}']),text=True,check=True)
subset.write_text('\n'.join(ddl+refs)+'\n')
print(len(ddl),len(refs))
