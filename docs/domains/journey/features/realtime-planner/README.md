# 온마루 실시간 여행 플래너

[05B 웹 전체 화면 · 클릭과 스크롤 규칙](experience/web-05b.md)

[전국 검색·일정 저장](contracts/api-and-data-contracts.md) · [TourAPI 실측](evidence/tour-gap.md) · [장소 검색 체험](place-search.html) · [통합 PRD](prd.md) · [인터랙티브 설계서](prd.html) · [Swagger](contracts/swagger.html)

- [무엇을 지켜야 하는가](reasoning/decision-log.md)
- [구현 전에 남길 기준선](evidence/baseline-and-metrics.md)
- [사용자 여정과 기능](experience/scenarios-and-wireframes.md)
- [공동 편집의 일관성 경계](contracts/api-and-data-contracts.md)
- [수용 조건과 장애 재현](quality/task-success-and-test-plan.md)
- [팀별 개발 순서](delivery/implementation-waves.md)
- [근거와 판정 순서](references/context-and-links.md)

## 검증과 공유

[전국 검색과 실시간 편집 성능 분석 · 2시간 부하, 20인·100인 전파](evidence/search-1008.md)


압축을 풀고 prd.html을 연다. API 전송은 꺼져 있다. contracts/planner-room.openapi.json은 Swagger와 목업용 통합 검토안이다. 승인 전까지 서버 배포 계약으로 사용하지 않는다.

저장소 루트에서 PyYAML, jsonschema, openapi-spec-validator가 설치된 Python으로 아래 명령을 실행한다.

~~~sh
python3 docs/domains/journey/features/realtime-planner/contracts/verify_contract.py
python3 docs/planning/map-collab/planner-draft/verify.py
python3 docs/planning/map-collab/planner-draft/schedule_replay.py
~~~

HTML을 다시 만들 때 Python Markdown과 로컬 prd-all-in-one-builder가 필요하다. prd.md와 prd-deck.json을 함께 수정하고 이 디렉터리의 render.py를 실행한다. Swagger는 별도 정적 산출물이다. SQL은 검토 전용이며 운영 DB에 적용하지 않는다. 부록의 코드 링크는 전체 저장소에서 사용한다.

[전주 상가정보 실험과 플래너 적용 판단](evidence/jeonju-semas.md)

- [장소 추가와 동행 반영 인계 기준](contracts/api-and-data-contracts.md#장소-추가-후-복귀와-동행-반영) · [플래너 ERD](../../../../database/azimutt/exports/onmaru-erd-planner.pdf) · [전체 ERD](../../../../database/azimutt/exports/onmaru-erd-full.pdf)
- 기존 place-review 파일은 복귀 화면 수정 전의 진단 기록이다.
