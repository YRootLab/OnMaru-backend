"""Run with Python Markdown and the local prd-all-in-one-builder skill installed."""
import html
import os
from pathlib import Path
import re
import sys
import markdown

root = Path(__file__).resolve().parent
skill = Path(os.environ.get("PRD_SKILL", Path.home()/".agents/skills/prd-all-in-one-builder"))
sys.path.insert(0, str(skill/"scripts"))
import render_prd_html as engine
import enhance_react_graphs as graphs

source = (root/"prd.md").read_text()
panels = []
for i, chunk in enumerate(re.split(r'(?m)(?=^## )',source)[1:]):
    title = html.escape(chunk.splitlines()[0][3:])
    body = markdown.markdown(chunk.partition('\n')[2],extensions=['tables','fenced_code','sane_lists'])
    body = body.replace('<table>', '<div class="om-scroll"><table>').replace('</table>', '</table></div>')
    panels.append(f'<details id="detail-{i}"><summary>{title}</summary>{body}</details>')
extra = '''
<style>
.om-links{display:flex;flex-wrap:wrap;gap:10px;margin:20px 0}
.om-links a{padding:10px 16px;background:#e5f3ee;color:#114d40;border-radius:10px;text-decoration:none;font-weight:600;font-size:15px}
.om-links a:first-child{background:#11594c;color:#fff}
#full{margin:64px auto;max-width:100%;font-size:16px;line-height:1.8;overflow-wrap:anywhere;scroll-margin-top:88px}
#full h2{font-size:28px}#full h3,#full h4{margin:26px 0 10px}
#full p,#full li{margin:10px 0}#full ul,#full ol{padding-left:24px}#full li{list-style:revert}
#full details{border-bottom:1px solid #819a983e;scroll-margin-top:82px}
#full summary{cursor:pointer;font-size:18px;font-weight:650;padding:18px 0}
#full details[open]{padding-bottom:22px}#full a{color:inherit;text-decoration:underline}
#full table{width:100%;border-collapse:collapse;font-size:15px;min-width:610px}
#full th,#full td{padding:10px;border:1px solid #8faba64a;text-align:left;vertical-align:top}
#full th,#full pre{background:#80989217}#full pre,.om-scroll{overflow:auto;max-width:100%;margin:16px 0}
#full pre{padding:16px;font-size:14px}
#full input,#full button{border:1px solid #889d9980;padding:10px;border-radius:8px;font:inherit;background:transparent;color:inherit;max-width:100%;cursor:pointer}
#full input{width:min(100%,380px);cursor:text}
@media print{#full pre{white-space:pre-wrap}#full table{min-width:0}#full input,#full button{display:none}}
</style>
<section id="full"><h2>전체 명세와 검증 기록</h2>
<p>화면 번호, API 이름, 오류 코드로 본문을 찾을 수 있습니다. 검색 결과를 펼쳐 브라우저의 찾기 기능으로 이동하세요.</p>
<input id="omquery" aria-label="명세 검색" placeholder="C23, trip_events, 409…"> <button id="omopen">모두 펼치기</button> <span id="omcount" aria-live="polite"></span>
''' + ''.join(panels) + '''
</section><script>
(()=>{
const q=document.querySelector('#omquery'),b=document.querySelector('#omopen'),all=[...document.querySelectorAll('#full details')];
function show(mode){const key=q.value.trim().toLowerCase();let n=0;
for(const d of all){d.hidden=!d.textContent.toLowerCase().includes(key);d.open=!d.hidden&&mode;if(!d.hidden)n++}
b.textContent=mode?'모두 접기':'모두 펼치기';document.querySelector('#omcount').textContent=n+'개 항목'}
q.oninput=()=>show(!!q.value);b.onclick=()=>show(b.textContent==='모두 펼치기');
document.querySelectorAll('.om-links a[href^="#detail"]').forEach(a=>a.onclick=()=>{q.value='';show(false);document.querySelector(a.hash).open=true});
window.addEventListener('beforeprint',()=>{q.value='';show(true)});show(false)
})()
</script>'''
base = graphs.enhance_document
def compile_report(document, report):
    # Strip an upstream WebGL shader development comment from the bundled asset.
    built = base(document,report).replace('// TODO make this a vec3, simplifies some code below','')
    links = '''<div class="om-links"><a href="place-search.html">장소 검색 체험</a><a href="#detail-3">카카오 저장 기준</a><a href="#doc-wireframes">화면 체험</a><a href="#doc-arch">실시간 흐름과 ERD</a><a href="#detail-1">FE · BE 측정 계획</a><a href="contracts/swagger.html">Swagger UI</a><a href="#full">전체 명세 검색</a></div>'''
    return built.replace('</h1>','</h1>'+links,1).replace('</article></main>',extra+'</article></main>',1)
graphs.enhance_document = compile_report
result = engine.render_prd_html(root,root/'prd-deck.json',root/'prd.html',react=True)
assert not result['small_fonts'], result
print(result)
