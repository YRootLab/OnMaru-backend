"""Render the sanitized five-minute rollup, without external resources."""
import csv
import sys
from pathlib import Path

source=Path(sys.argv[1])
rows=list(csv.DictReader(source.open()))
assert len(rows)==24
svg=['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 500" role="img" aria-label="2시간 발행량과 미발행 대기 시간. 60~65분 구간 최대 4.25초.">',
     '<rect width="960" height="500" fill="#fff"/>',
     '<g font-family="Pretendard,Apple SD Gothic Neo,sans-serif" fill="#1b302e">']
def label(x,y,s,size=14,weight=500,fill="#1b302e"):
    svg.append(f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{weight}" fill="{fill}">{s}</text>')
label(36,39,"온마루  /  2시간 공동 편집",23,700)
label(685,37,"5분 단위  ·  로컬 Docker 실측",15)
for y,k,cap,title in [(232,'published_delta',7000,'발행량 추정  ·  건'),(435,'oldest_ms_max',5000,'가장 오래된 미발행 이벤트  ·  초')]:
    label(36,y-155,title,16,600)
    for n in (0,0.5,1):
        h=130*n
        label(36,y-h+5,f'{n*cap/(1000 if y==435 else 1):g}',12)
        svg.append(f'<path d="M83 {y-h}h840" stroke="#e5ebe9"/>')
    for i,r in enumerate(rows):
        v=float(r[k])
        h=130*v/cap
        c='#ba4c20' if y==435 and i==12 else ('#13775d' if y==232 else '#637fa0')
        svg.append(f'<rect x="{87+i*35}" y="{y-h}" width="27" height="{h}" rx="2" fill="{c}"><title>{r["minute_start"]}~{r["minute_end"]}분 · {v:g}</title></rect>')
label(543,311,"60~65분  ·  4.25초",15,700,"#a6401c")
for i in range(5):
    label(79+206*i,464,f'{i*30}분')
svg.append('</g></svg>')
source.with_suffix('.svg').write_text('\n'.join(svg))
