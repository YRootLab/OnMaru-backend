# 온마루 여행 플래너 FE 기획 · 둘이 편집해도 내가 보고 있던 일정 지키기

2026-12-23 · [#1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) · [Figma 최신 사용 흐름](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2) · [BE 설계와 ERD](journey-planner-be.md)

**첫 시연은 두 브라우저로 한다.** 지민이 전주한옥마을을 둘째 날로 옮기는 동안 서연이 남부시장 체류 시간을 바꾼다. 지민에게 바뀐 도착 시각을 보여 주고 다시 놓을 기회를 준다. 연결을 끊었다 복구해도 두 사람의 목록, 지도, 계획표가 일치하고, 저장본에는 검토한 내용만 남아야 한다.

이 문서는 화면을 제품으로 만들기 위한 제안이다. Figma에서 확인한 배치와 화면 전환 예시, 아래에서 제안하는 실제 동작을 구분한다. 기존 FE 협업 영역은 6절에서 정적으로 검토했다. 실제 성능은 측정 전이다. 기존 [PRD](journey-planner-v5-prd.md)와 [여러 날 방문 제안](multi-day-visits-and-plan-export.md)의 화면 설명이 다르면 아래 기준으로 검토한다.

**바로 작업하려면** [OpenAPI](planner-draft/planner.openapi.yaml)와 [예시 데이터](planner-draft/examples.json)를 열고 6절 현행 코드 → 7절 인수 테스트 → 8절 협의표 → 9절 실험 순으로 검토한다.

<a id="planner-experience"></a>

## 핵심 경험 · 일정이 바뀌면 가능한 자리를 다시 보여 주기

**첫 시연의 완성형**. 지민이 한옥마을을 둘째 날로 옮기려 한다. 다음 약속은 12시 20분 다도 체험이다. 처음에는 10분 여유가 있지만, 서연이 시장에서 20분 더 머물기로 한다. 온마루는 늦는 이유와 **체험 뒤 13시 10분에 갈 수 있는 대안**을 보여 준다. 사용자가 승인하기 전까지 예약과 원래 방문을 지킨다.

[BE의 시간 계산과 동시성 규칙](journey-planner-be.md#planner-engine)과 [C23 공통 예제](planner-draft/schedule-c23.json)를 기준으로 만든 개발 제안이다. 기존 G2 일정 목록과 장소 추가·순서 변경·시간 분석 화면을 사용한다. 지도 조회 개선은 [별도 10절](#viewport-fe)에 둔다.

### 1. 사용자가 결정을 내리는 순간

| 상황 | 웹 | 모바일 |
|---|---|---|
| S02에서 새 장소 추가, S36에서 이동, S49에서 온이 추천 채택 | 기존 일정의 두 행 사이에 예상 방문과 앞뒤 이동 시간을 넣는다. 사이드바 안에서 바로 비교한다. | 손잡이를 짧게 누르면 ‘날짜와 위치 선택’을 연다. 길게 누른 채 달력 위에 머물면 그날만 미리 본다. 키보드와 터치 모두 같은 위치 선택을 쓴다. |
| 넣을 수 있음 | ‘10:50~11:50 전주한옥마을’ 아래에 ‘다도 체험까지 10분 여유’를 표시한다. 다른 행은 유지한다. | 시트 안에 앞 장소 → 새 방문 → 다음 약속만 남기고 확정 동작은 하단에 한 번 둔다. |
| 동료가 수정함 | ‘서연이 남부시장에 20분 더 머물기로 했어요.’ 변경된 종료 10:40 → 11:00을 보여 주고 예전 미리보기는 확정할 수 없게 한다. | 시트 높이와 입력을 유지한다. 변경 안내는 한 번만 읽는다. 작성자를 모르면 ‘남부시장 일정이 바뀌었어요’로 표시한다. |
| 예약과 충돌함 | ‘12:20 다도 체험에 10분 늦어요’와 예상 도착 12:30을 보여 준다. ‘체험 뒤 13:10에 넣기’와 ‘직접 조정’을 제공한다. | 첫 화면에 사유와 다음 가능한 자리 하나를 보여 준다. 다른 날은 날짜 선택에서 찾는다. 닫으면 원래 자리로 돌아간다. |
| 대안 선택 | ‘13:10~14:10 · 체험에서 도보 10분’을 서버에서 확인한 뒤 ‘2일차로 옮기기’로 확정한다. | 확정하면 2일차에 밑줄을 옮기고 새 행으로 스크롤한다. 실행 취소 안내가 장소 추가 버튼을 가리지 않게 한다. |
| S21~23 검토 | 변경된 두 날의 체류·이동·대기를 비교한다. 주간 분석과 저장에서 같은 합계를 쓴다. | 해당 주의 날짜별 막대에서 변경한 날로 바로 돌아간다. 주 전체를 다시 선택시키지 않는다. |

**정시 도착과 빈 시간은 구분한다.** 대안에서 시장 종료는 11:00, 체험 장소 도착은 11:10, 체험 시작은 12:20이다. 체험 전 대기 70분과 하루 활동 4시간(체류 210분 + 이동 30분)을 따로 보여 준다. 하루 전체 범위 09:00~14:10을 활동 5시간 10분으로 표시하면 오류다. 비용은 입력한 1곳 10,000원이며 3곳은 미입력이다.

### 2. 어디에 넣을지 제안하는 규칙

1. 사용자가 정한 날짜와 위치부터 확인한다. 가능하면 그 자리를 유지한다. 문제가 있거나 ‘다른 자리 찾기’를 눌렀을 때만 후보를 펼친다. 새 화면이나 상시 추천 배너는 추가하지 않는다.
2. 이미 읽은 날짜에서 고정 약속, 하루 종료, 이동 시간을 검사한다. 확인 가능한 후보를 먼저 보여 주고 나머지는 ‘이동 시간 확인 필요’로 구분한다. 새로 생기는 앞뒤 이동과 원래 자리의 연결 시간도 확인한다. 모르는 시간을 0분으로 넣지 않는다.
3. 같은 날을 우선하고, 기존 일정 중 시각이 바뀌는 방문 수 → 추가 이동 분 → 사용자가 고른 자리와의 순서 차이 → 날짜·순번으로 정렬한다. 추가 이동은 새 두 구간 합계에서 사라진 직행 구간을 뺀다. 다른 날 이동은 원본 구간 변화도 포함한다. 상위 세 곳까지만 보여 준다. 순서 비교가 어려운 다른 날은 기존 방문 수와 이동 차이를 먼저 쓰고 날짜·순번으로 마무리한다.
4. 예를 들어 ‘다도 체험 뒤 · 13:10~14:10 · 기존 예약 유지’로 선택 근거를 표시한다. 합리적인 자리가 없으면 다른 날짜 선택과 이동 시간 입력을 제시한다. 고정 시각 해제, 체류 단축, 다른 사람의 일정 삭제를 자동 실행하지 않는다.
5. 초기 범위는 사용자가 연 날짜다. 다른 주를 선택하면 그 주를 먼저 읽는다. 휴대폰에서 60일 전체를 불러오거나 후보마다 서버를 호출하지 않는다. 여행 전체 비교는 BE 후속 제안이다. 온이 설명은 확정된 시각과 후보만 사용한다.

### 3. FE 구현을 다섯 단계로 나누기

| 순서 | 개발할 부분 | 성공 기준 |
|---|---|---|
| ① 일정 데이터 | dayId별 방문 순서, stopId별 상세, 인접한 쌍의 구간을 저장한다. 사용자 입력은 확정본 밖에 둔다. | 같은 장소를 다른 날 재방문해도 서로 다른 기록이다. |
| ② 기기 내 계산 | 드래그 시작 시 영향 날짜의 시간 한계를 계산한다. 포인터가 같은 두 이웃 사이에 있는 동안은 다시 계산하지 않는다. | 드래그 중 preview 호출 0건. 후보의 여유와 상세 시간은 BE의 예제와 일치한다. |
| ③ 화면 갱신 | 드래그 그림자·시간 안내만 별도 구독한다. 리스트는 변경된 날짜와 행, 지도는 바뀐 핀과 이동 구간만 갱신한다. | 커서만 움직일 때 일정 행 커밋 0건. 기존 약속과 첫 표시 행의 위치가 튀지 않는다. |
| ④ 동시 편집 | 확정본 위에 이번 의도만 그린다. 놓으면 preview를 한 번 보내고 사용자가 확인하면 같은 명령으로 editPlan을 호출한다. | 늦은 응답이 최신 미리보기를 덮지 않는다. 재시도 시 중복 방문 0건. |
| ⑤ 복구와 검토 | 원본·목적지 양쪽 결과를 모아 목록, 합계, 지도에 한 번에 적용한다. 검토 버전 변경 시 다시 확인한다. | 주를 가로질러 옮겨도 중복·유실된 중간 화면 0개. 두 사용자의 저장 전 검토가 같은 revision에서 일치한다. |

**어떤 변경이 계산을 무효화하는가.** 후보는 플랜 ID, 두 날짜의 버전, 메타 버전, 원본 방문 버전, 이웃 ID, 이동 수단·분, 체류와 고정 시각을 기준으로 다시 계산한다. 화면 요청마다 별도 순번을 붙여 취소 뒤 늦게 온 결과를 버린다. 메모 변경은 본문과 검토만 갱신한다. 임대 변경은 조작 가능 여부를 재검사한다. 계산 결과가 같아도 권한이나 편집권을 얻었다고 간주하지 않는다.

**7→8일차를 넘을 때**. 원본과 대상이 서로 다른 주라면 두 `readPlan(anchorDayId)` 응답을 임시로 모은다. 두 응답의 planRevision이 같고 이번 명령의 영수증에 있는 planRevision 이상일 때만 한 번에 반영한다. 같아질 때까지 무제한 호출하지 않는다. 한 번 재조회해도 다르면 마지막 일관된 화면에 ‘변경 내용 확인 중’을 남기고 동기화 후 재시도한다. 다른 변경 알림이 더 있다면 7.2절의 누락 복구까지 끝내고 저장을 연다. 한 주만 표시 중이면 다른 주를 무효화하고 다음 진입 시 읽는다. 예전 상세를 최신 summary와 섞어 보여 주지 않는다.

### 4. 함께 실행할 테스트와 포트폴리오

| 사례 | FE와 BE가 같이 재현할 입력 | 기대 결과 |
|---|---|---|
| C23 예약이 있는 날짜로 이동 | 목업의 `before → preview → remote → stale → conflict → alternative` 순서로 재생 | 10분 여유 → 옛 버전 409 → 새 버전 10분 지각 422 → 13:10 대안 200. 대안 확정 전 A의 쓰기 0건 |
| C24 이동 시간 미정 | 다도 체험 직전 구간을 미정으로 변경했다가 0분으로 확인 | 미정에서는 정시 보장 문구 없음. 확인 뒤 여유 재계산. 고정 시작 12:20은 유지 |
| C25 주 경계와 역순 수신 | 7일차 마지막 방문을 8일차로 이동. 응답과 WS 도착 순서를 뒤집고 원본 주 조회만 지연 | 보이는 방문이 두 곳에 동시에 나타나지 않는다. 이전 응답이 더 최신 화면을 되돌리지 않는다. |
| C26 저장 중 변경 | R43 검토 중 동료가 메모만 변경하고 A가 R43으로 보관 | 검토 갱신 후 새 버전으로 저장. 기존 개인 사본 불변. 시간표 재계산 불필요 |
| C27 긴 여행 | 60일·299방문에서 300번째 추가와 301번째 추가를 차례로 실행 | 300번째 성공, 301번째는 PLAN_LIMIT과 함께 입력 보존. 기존 방문 이동은 계속 허용 |

C23의 JSON은 마지막 대안 미리보기까지 제공한다. 최종 확정·전파는 C3 방식으로 따로 검증한다. C24~27은 통합 테스트 계획이다. **FE 비교 실험**은 같은 드래그 경로를 전체 목록 구독, 날짜별 구독, 행별 구독에 재생한다. 한 번에 한 조건만 바꾼다. 390px 모바일과 1320px 웹에서 드래그 프레임 p95, 포인터 입력→후보 표시 p95, 행 커밋 수, 주 경계 스크롤 오차, 확정→상대 화면 반영을 기록한다. C23에서는 대안을 선택해 일정을 마치기까지 탭 수와 실패 후 재입력 횟수도 잰다.

**팀이 먼저 합의할 세 가지**. 고정 약속 자동 변경 금지, 미정 이동과 확인된 0분 구분, 충돌 뒤에는 사용자가 대안을 확인하고 확정하기다. FE는 C23 JSON으로 화면과 복구를 만들고 BE는 동일 입력으로 preview·확정의 일치와 원자성을 검증한다. [일정 계산 실험](planner-draft/schedule_replay.py)의 계산 횟수는 FE 렌더링 실적과 구분한다.

## 1. 화면을 따라 정하는 출시 범위

| 우선순위와 근거 화면 | 사용자가 끝내는 일 | 구현과 디자인에서 채울 부분 |
|---|---|---|
| P0 [S01 · 편집](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-5), S08~10, S17~18D | 제목을 수정하고 여행 기간을 고른다 | 제목은 30자 제안, 모바일 두 줄. 한글 조합 중 Enter 무시, 완료·blur는 한 번만 전송. 실패 시 입력 유지. 서울 날짜로 양 끝 포함 1~60일, 단축 전 제외될 방문과 이동·취소 선택 표시 |
| P0 [S01S · 경계](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1707) → [S01A · 둘째 날](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1736) | 하루씩 읽거나 날짜를 바로 찾는다 | G2 연속 목록과 고정 달력. 선택·밑줄·추가는 초록, 지도 경로는 S44의 7색과 번호. 다음 날 버튼, 모바일 지도 버튼, 중복 저장 버튼 제외 |
| P0 [S02~07C](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-162), S26~30, S45~47 | 날짜 끝이나 두 방문 사이에 장소·비용·메모를 넣는다 | 온마루 검색과 독립 입력, 카카오맵 열람을 분리한다. 검색어와 결과를 입력란으로 넘기지 않는다. 식당·숙소는 이름만으로 추가, 유형별 기본 그림과 위치 지정은 선택. 주소 실패 시 핀 또는 위치 미정 유지. 지출 미입력과 0원 구별 |
| P0 [S36D~F](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1275), S35~39 | 재정렬·날짜 이동·삭제 후 결과를 확인한다 | 사진·오른쪽 시각·손잡이 유지. 드래그 도중 원격 변경, 대상 삭제, 이동 불가, 실행 취소 거절 시안을 추가한다 |
| P0 [S31~34](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1497) | 친구를 초대하고 다른 사람이 편집하는 장소를 확인한다 | 초대 만료·정원 초과·읽기 전용·임대 만료·재접속 표시. 참여자 색과 커서 색을 맞추고 이름 병기. 공유 메모와 개인 대화 범위 표시 |
| P0 [S21~25](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1324), S40~40C | 한 주의 부담을 비교하고 여행 전체를 내 플랜에 저장한다 | 웹은 시간 격자, 모바일은 날짜별 목록과 막대. 체류·이동 범례와 숫자 병기. 검토 중 변경 시 바뀐 날짜만 강조. 저장 후 개인 사본 읽기와 원본 편집 구분 |
| P1 [S01D/B/E](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1577), S01C | 온기를 확인하거나 지도마루에서 주변 장소를 골라 담는다 | 기준일·집계 지역과 축소 안내. 정보 없음과 한적함 구분. 온기 끄기와 도구 분리. 플랜에서 돌아오면 지도 중심·줌·선택 장소 복원 |
| P1 [S48~50](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-699), S11~16 | 이전 대화나 새 추천에서 장소만 가져온다 | 대화 없음·추천 없음·이미 담음·생성 중단 구분. 날짜와 시각을 확인한 뒤 일반 방문 추가와 같은 명령 사용. 대화 원문 공유 금지 |
| P2 [S41~43](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-274), S21P1/P2 | 저장한 여행을 다시 읽거나 PDF로 남긴다 | 최신 4장 일기 기준. AI 상상임을 명시하고 생성 중·한도·재열람 구분. 내 여행은 무배경, 이전 장은 얇은 테두리. PDF는 선택 주와 전체 기간을 구분하고 인쇄 미리보기 확인 |

P0는 초대 → 한옥·내 장소 추가 → 함께 이동 → 검토 → 보관 → 다시 열기가 끝나는 범위다. 온기·온이·PDF가 실패해도 이 경로를 막지 않는다. 온이의 여행 당일 알림은 권한과 발송 정책 합의 전까지 화면 내 오늘 여정만 제공한다.

<details>
<summary>작업별 웹·모바일 Figma 링크와 API 대응표 펼치기</summary>

### Figma에서 구현 항목 찾기

[사용 흐름 섹션](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2)에서 S 번호가 붙은 웹 75개, 모바일 75개와 공통·보조 프레임 7개를 이름으로 대조했다. 대표 화면은 직접 열어 확인했다. 아래 표는 프레임과 작업의 대응이며 모든 상태의 시각 검수가 끝났다는 뜻은 아니다. 웹 전용 S03B는 유형 예시, 모바일 전용 S01C는 온이 선택이다.

| 작업 | 웹 | 모바일 | 연동 범위 | 검증 |
|---|---|---|---|---|
| 진입·목록·제목 | [S01-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-5) [S01A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1553) [S01S-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1426) [S08-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-489) [S09-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-646) [S10-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-804) | [S01-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1623) [S01A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1736) [S01S-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1707) [S08-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2015) [S09-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2117) [S10-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2220) | findRoomPlan → createPlan 또는 readPlan, rename. 패널 접기는 로컬 | C6·8 |
| 지도 | [S01B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1895) [S01D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1577) [S01E-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-2220) [S30-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-755) | [S01B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=176-426) [S01C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=176-452) [S01D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=177-430) [S01E-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=177-477) [S30-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1259) | map/info·heat → addVisit. 겹친 경로 필터와 오늘 안내는 로컬 | C6·8 |
| 검색·직접 장소 | [S02-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-162) [S03-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-194) [S03A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=221-1111) [S03B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=133-586) [S03C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1597) [S04-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-235) [S06-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-292) [S07-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-332) [S07A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1095) [S07B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1099) [S07C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1097) [S26-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-124) [S27-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-149) [S28-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-166) [S29-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-198) | [S02-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1725) [S03-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1757) [S03A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=221-1143) [S03C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1643) [S04-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1798) [S06-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1855) [S07-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1895) [S07A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1217) [S07B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1221) [S07C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1219) [S26-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-251) [S27-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-276) [S28-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-293) [S29-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-325) | previewPlan → editPlan. addVisit·updateVisit·removeVisit, 위치 실패 시 null | C9·16 |
| 기간·색상 | [S17-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1031) [S18-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1116) [S18A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1095) [S18B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1097) [S18C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1099) [S18D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1130) [S44-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1112) | [S17-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2424) [S18-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2509) [S18A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1384) [S18B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1386) [S18C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1388) [S18D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1419) [S44-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1796) | 달력 탐색은 로컬, 적용 시 shiftRange·resizeRange·setPalette | C10 |
| 방·임대·기록 | [S31-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1497) [S32-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1544) [S33-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1579) [S34-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1600) [S35-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1615) | [S31-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1813) [S32-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1860) [S33-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1895) [S34-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1916) [S35-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1931) | 방 상세·초대·포커스·listLeases·listChanges. 복원 보류 | C4·7·12 |
| 순서·메모·삭제 | [S36-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1646) [S36A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-2) [S36B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1179) [S36C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1186) [S36D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-323) [S36E-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-644) [S36F-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-369) [S37-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1673) [S38-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1750) [S39-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1765) [S45-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1150) [S46-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=79-276) [S47-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=88-1989) | [S36-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1962) [S36A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-742) [S36B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1301) [S36C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1308) [S36D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1275) [S36E-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1576) [S36F-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-1089) [S37-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1989) [S38-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-2066) [S39-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-2081) [S45-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1834) [S46-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=79-641) [S47-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=88-3792) | moveVisit·updateLeg·removeVisit, acquireLease → renewLease → saveMemo 또는 updateVisit → releaseLease | C1~4·11 |
| 검토·PDF·보관 | [S21-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1324) [S22-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1396) [S23-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1462) [S24-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1540) [S25-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1615) | [S21-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2722) [S22-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2799) [S23-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2873) [S24-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2945) [S25-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-3015) | 해당 주 readPlan, 전체 reviewPlan → saveExport. 인쇄는 FE | C5·13·15 |
| 개인 기록 | [S40-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-193) [S40A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=223-1205) [S40B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=190-27) [S40C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-304) [S41-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-274) [S41B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-3) [S41C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-22) [S41D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-41) [S42-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-329) [S43-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-349) | [S40-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-421) [S40A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=223-1315) [S40B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=190-146) [S40C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-391) [S41-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-502) [S41B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-162) [S41C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-181) [S41D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-200) [S42-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-557) [S43-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-577) | listMyPlans → readPlan, listExports → getExport, requestDiary → getDiary | C5·13, BE B4 |
| 개인 탐색·추천 | [S11-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-855) [S12-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-877) [S13-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-906) [S14-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-938) [S15-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-981) [S16-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1019) [S48-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-699) [S49-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1046) [S49A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=196-10) [S50-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=188-41) | [S11-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2248) [S12-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2270) [S13-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2299) [S14-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2331) [S15-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2374) [S16-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2412) [S48-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1399) [S49-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1433) [S49A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=196-153) [S50-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=188-512) | explorations → 완결된 추천 선택 → previewPlan → editPlan | C14 |

공통 검색은 [S02A-X](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=133-178) · [S02B-X](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=118-2003) 화면을 따른다. 인쇄는 [S21P1](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1658) · [S21P2](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1697)에 연결한다. 보조 설명 프레임 세 개는 핀 선택 → 방문 상세 → 팀 메모 전환을 가리킨다.

</details>

## 2. 스크롤·지도·드래그가 서로 싸우지 않게 하기

**선택 날짜의 소유자는 한 번에 하나다.** 웹은 왼쪽 패널만 스크롤하고 모바일은 시트를 펼친 뒤 내부 목록이 스크롤을 이어받는다. 시트를 내릴 때는 목록 최상단이나 손잡이에서만 시트로 제어를 넘긴다.

| 입력 | 목록과 달력 | 지도 |
|---|---|---|
| 손으로 스크롤 | 일자 헤더가 고정 달력 하단을 통과하면 선택 변경. 마지막 날이 짧으면 바닥 도달 시 마지막 날 선택. 7→8, 14→15 등 경계에서만 주 범위를 넘긴다 | 기존 마커 강조만 변경. 사용자가 움직인 지도 중심은 유지 |
| 날짜 탭·키보드 | 해당 dayId로 이동. 도중에 지나친 날짜는 무시. 도착 또는 사용자의 스크롤 개입 시 자동 이동 해제 | 해당 날짜의 좌표 있는 방문에 한 번 맞춤. 빈 날은 기존 지도 유지 |
| 핀 선택 | stopId로 해당 행에 초점. 같은 좌표면 날짜·시각 선택 목록을 먼저 표시 | 지도 선택이 다시 스크롤 이벤트를 만들지 않도록 입력 출처 구분 |
| 손잡이 드래그 | 짧은 탭은 이동 메뉴, 길게 누르면 드래그. 가장자리 자동 스크롤, 날짜 위에 머물면 대상 일자 미리보기. 놓을 때 1회 전송 | 임시 경로는 점선. 취소 시 원래 날짜·스크롤 복원 |

- 각 날짜의 높이를 측정하고 헤더 위치는 관찰자로 추적한다. 이미지 자리를 먼저 확보하고, 앞쪽에 원격 삽입이 오면 화면 첫 방문의 ID와 픽셀 오프셋을 복원한다. 긴 일정에서만 날짜 단위 가상화를 비교한다. 드래그 원본과 포커스 행은 유지한다.
- 각 날의 마지막에만 ‘장소 추가’를 둔다. 빈 날은 날짜와 한 개의 추가 동작을 한 행으로 묶는다. 구간을 누르면 수단·시간과 ‘이 사이에 추가’를 제공한다. 지도 선은 방문 순서이며 길 안내로 표시하지 않는다. 위치 미정 구간을 건너뛰어 두 핀을 잇지 않는다.
- 합계는 날짜별 체류와 확인된 이동의 합이다. 대기는 따로 표시한다. 이동 미정이면 ‘이동 1구간 미정’과 확인된 소계를 노출한다. 주간 막대는 같은 분 단위 축을 쓰며 3시간을 넘으면 축을 함께 늘린다. 7일 이하면 주 탭을 숨기고 60일의 마지막은 57~60일차다.
- 320·390·768·1320px, 글자 확대 200%, 긴 한글·영문 제목, 일본어·중국어 줄바꿈을 확인한다. 손잡이·날짜 버튼은 최소 44px 터치 영역을 확보한다. 키보드 이동 메뉴에 날짜와 앞뒤 장소를 제공하고 변경 결과는 보조기기에 한 번만 알린다. 모션 감소 시 즉시 이동한다.

## 3. FE가 책임지는 동시성

서버 확정본을 `daysById / stopsById / stopIdsByDay / legs`로 저장한다. 렌더 키는 stopId다. 같은 장소를 두 번 방문해도 구분된다. `pendingByOpId`의 낙관적 변경과 `draftByStopId`의 미저장 입력은 별도로 둔다. 지도 SDK 객체, 스크롤 위치, 커서는 공유 여행 데이터에 넣지 않는다.

1. **읽기 경합** — 검색어·지도 범위·온기 표시 여부를 요청 키로 삼는다. 이전 읽기는 취소하고 가장 최근 세대의 응답만 반영한다. 잠깐 껐다 켜도 과거 응답이 새 레이어를 덮지 않게 한다. 지도 이동 종료 후 같은 범위의 진행 중 요청을 합친다. 늦은 검색 결과가 ‘내 장소’ 입력을 초기화하면 실패다.
2. **쓰기 경합** — 서버 호출 전에 대상 일자 버전, stopId, 이웃 ID와 opId를 고정한다. 겹치는 날짜의 쓰기는 큐에 넣고 앞 명령 확정 후 재검증한다. 무관한 메모 편집은 독립 진행한다. 다른 탭도 별도 세션이다. 전송 후 취소·타임아웃을 서버 실패로 단정하지 않는다.
3. **확정과 복구** — [BE 연동 규약 4.3](journey-planner-be.md)에 따라 WS의 `PLAN_CHANGED`는 다시 읽을 날짜를 알려 준다. 내 opId가 먼저 도착해도 HTTP 영수증에서 처리 결과와 생성된 stopId를 확인한다. 알림만으로 적용한 revision을 올리지 않는다. 번호가 비면 `changes`로 누락된 날짜를 찾고, 이력이 끊겼으면 요약과 현재 주를 다시 읽는다. 늦게 도착한 응답으로 확정 버전을 낮추지 않는다. 쓰기 결과가 불명확하면 같은 본문과 opId로 재시도한다.
4. **충돌** — 내 변경 한 건의 미리보기만 걷어낸다. 전체 화면을 옛 캐시로 되돌리면 서연의 수정도 사라진다. `409`에서는 최신 순서와 내 의도를 병기한다. 다시 적용은 새 버전·새 opId다. ‘실행 취소’도 현재 상태를 검증하는 역명령이다. 권한이 사라지면 구독과 민감 캐시를 정리한다.
5. **저장** — 제목의 자동 반영은 공동 초안에 한정한다. 미확정 쓰기가 있으면 검토 확정을 잠시 막고 이유를 표시한다. 검토한 전체 여행 버전만 보관한다. PDF와 일기는 저장본 버전을 표시한다.

React를 쓴다면 행 단위 구독과 참조 유지로 변경된 행만 다시 그린다. 지도는 stopId별 마커 레지스트리에서 차이만 적용한다. 커서는 프레임 단위로 합치고 오래된 좌표는 버린다. 일정 명령은 버리지 않는다. 지도 SDK·PDF·일기 모듈의 지연 로딩은 첫 목록 표시와 지도 사용 가능 시각을 같이 측정해 결정한다.

## 4. 둘이 같은 데이터로 재현할 인수 테스트

[BE의 명령과 테스트](journey-planner-be.md)에서 같은 식별자를 쓴다. 예시는 2027년 1월 16일 시작, 아시아/서울 기준이다. 시간은 사용자가 확인한 예시다.

| ID | 두 브라우저에서 하는 일 | 화면에서 확인할 결과 |
|---|---|---|
| C1 정상 이동 | 1일차 경기전 10:00~10:40 → 도보 20분 → 오목대 11:00~11:40 → 도보 10분 → 전주한옥마을 11:50~12:50. 마지막 방문을 2일차 풍남문 09:00~09:30 → 도보 10분 → 남부시장 09:40~10:40 뒤로 옮긴다. 새 이동 10분 확인 | 1일차 2곳·100분, 2일차 3곳·170분. 한옥마을 10:50~11:50, 방문 메모 유지. 두 날 합계 270분. 지도 선은 각각 1개·2개 |
| C2 동시 편집 | C1을 초기화. A가 드래그 중 B가 남부시장 체류를 60→80분으로 먼저 확정 | A의 옛 요청 거절. ‘남부시장 일정이 20분 늘었어요. 11:10에 넣을까요?’ 재확인 후 12:10 종료. B의 변경 보존 |
| C3 역순·중복 | A가 놓자마자 응답을 지연하고 WS를 두 번 전달하거나 한 건 누락한다. 같은 요청 재시도 | 이동과 알림은 각 1회. 누락 시 동기화 상태 후 양쪽 순서·합계가 같아진다 |
| C4 임대·삭제 | 같은 계정 다른 탭에서 메모 편집. 첫 탭 통신 중단 후 다른 사람이 삭제 | 만료된 입력을 자동 전송하지 않는다. 삭제 안내와 초안 복사, 다음 행 초점. 삭제된 방문이 되살아나지 않는다 |
| C5 보관 | 검토 중 상대가 편집. 재검토 후 저장 버튼 연타, 초대 만료 뒤 개인 보관본 열기 | 옛 검토는 교체되지 않는다. 저장본 1개, 보관 시점의 일정만 열림 |
| C6 지도 경합 | 온기 켜기 → 지도 이동 → 끄기, 응답은 역순 도착. 7일차에서 8일차로 스크롤 | 온기 잔상과 불필요한 지도 재중심 0건, 둘째 주 밑줄과 날짜 일치 |

## 5. 포트폴리오 실험 계획

아래 수치는 **출시 후보 목표**다. 측정값은 아직 없다. 먼저 정확성을 통과한 뒤 같은 커밋의 기능 플래그로 한 번에 한 변경만 비교한다.

| 질문 | 대조군 → 실험군 | 측정 방식과 목표 |
|---|---|---|
| 첫 화면이 가벼워졌나 | SDK·PDF 동시 로드 → 목록 우선, 부가 기능 분할 | Lighthouse 모바일 5회 중앙값, 번들 전송량, LCP 요소와 지도 준비 시각. 현장 LCP p75 ≤ 2.5초, INP p75 ≤ 200ms를 별도로 추적 |
| 커서가 움직일 때 목록이 다시 그려지나 | 상위 전체 구독 → 행별 구독·커서 격리 | 20명 모의 커서 10Hz 60초. React Profiler에서 커서만으로 발생한 방문 행 커밋 0회. 초당 프레임·장시간 작업도 기록 |
| 60일을 내려도 날짜가 맞나 | 전체 렌더 → 날짜 단위 가상화 | 60일·300방문 합성 데이터로 7↔8, 56↔57 경계 각 30회. Performance trace의 프레임 간격 p95 ≤ 32ms, 선택 오류 0건. 개선이 미미하면 단순 목록 유지 |
| 낙관적 이동이 안전한가 | 응답 후 렌더 → 로컬 미리보기와 서버 검증 | 놓기부터 첫 화면 반영 p95 ≤ 100ms, 커밋 후 상대 화면 반영은 별도 집계. C1~C5 각 100회 후 유실·중복 0건 |
| 탐색이 편집을 방해하나 | 모든 이동마다 조회 → 이동 종료 시 병합·오래된 응답 무시 | 동일 10회 지도 이동에서 요청 수·전송량·마지막 유효 결과 지연 비교. C6 실패 0건 |

**측정 절차** — 프로덕션 빌드, 동일 브라우저 버전·기기·네트워크 설정·데이터 시드 고정. 14일·14방문 기본과 60일·300방문 스트레스 조건을 분리한다. Playwright 두 context와 별도 동일 계정 탭으로 테스트한다. 정상 RTT 40ms와 지연 400ms·재접속을 분리한다. 현장 지표가 없으면 실험실 결과만 표기한다.

**남길 증거** — 두 화면 녹화, 비식별 네트워크 타임라인, React 커밋 비교, 지도 마커 생성·갱신 횟수, 실패를 재현하는 테스트. BE와 동일한 runId와 opId로 요청과 화면 반영을 연결한다. 시계가 다른 기기 간 시각을 그대로 빼지 않는다. 단일 테스트 러너의 단조 시계로 양쪽 완료를 관찰한다.

면접에서는 “두 명이 편집할 때 한 요청의 실패가 상대 편집까지 지우던 상황을 어떻게 재현하고 막았는가”를 중심으로 설명한다. 결과표에는 commit, 조건, n, 전후 p50·p95, 오류 건수, 메모리 증가량과 채택 여부를 남긴다. 실패한 최적화도 원인과 제거 이유를 기록한다.

## 6. 기존 FE에서 가져올 것과 고칠 것

2026-12-23에 [OnMaru-Frontend develop의 지도 협업 코드](https://github.com/YRootLab/OnMaru-Frontend/tree/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration)를 확인했다. 아래는 정적 코드 검토 결과다. 실제 브라우저에서 재현한 결과는 아직 없다. [설계 파일](planner-draft/)의 v0.3와 [BE 8절](journey-planner-be.md)을 함께 사용한다.

| 현재 접점 | 발생 가능한 문제 | FE 수정과 BE 합의 |
|---|---|---|
| [MapCollabProvider 114~115행](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/MapCollabProvider.tsx#L114-L115) | BE는 변경분만 주는데 reducer가 전체 배열을 바꾼다. 지민 다음에 서연만 움직이면 지민이 사라질 수 있다 | memberId별 Map에 덮어쓰고 명시적 null 쌍·퇴장·만료만 제거. 서버는 최신 좌표를 한 번에 분리해 전송한다 |
| [CollabCursorsOverlay](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/CollabCursorsOverlay.tsx) | mousemove와 전체 ctx 의존. 모바일 터치 의미가 없고 업데이트마다 리스너를 다시 붙일 수 있다 | Kakao 좌표 변환과 CustomOverlay 재사용. 지도 ref와 안정적인 송신 함수에만 구독. 터치는 지도 탭 또는 장소 선택 순간만 표시하고 팬·핀치 중에는 숨긴다 |
| Provider 415~422행 | 100ms 제한 직후 mouseleave도 버려져 잔상이 남을 수 있다 | 지우기는 throttle 통과, 대기 중인 이동 취소. 일반 위치 10Hz, 포인터가 떠나면 즉시 null 쌍, 유실 시 3초 만료 |
| Provider 59~74행 | WELCOME에서 role을 MEMBER, online을 true로 조립한다 | 방 상세의 역할을 보존한다. 입장 후 멤버를 다시 조회하고 조회 중 수신한 PRESENCE를 재적용한다. 역할 확인 전 방장 메뉴를 감춘다 |
| [types.ts](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/types.ts)와 Provider 429행 | invite.id를 기대하나 BE DTO에는 없다 | ID는 과도기 선택 필드다. 없으면 철회 동작을 감춘다. 토큰을 ID로 대체하지 않는다 |
| [api.ts](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/api.ts)와 Provider 197~255행 | 기존 재연결은 lastSeq 기반이다. 4010만 별도 종료하여 탭 교체 후 반복 접속할 수 있다 | 기존 지도 접속 유지. 플래너는 `?planner=1`로 접속하고 4000 교체와 4010 종료를 구분한다. 이전 세대의 onclose가 새 소켓을 비우지 못하게 연결 객체를 비교한다 |

### 상태를 누가 바꾸는가

| 상태 | 소유자와 키 | 갱신 조건 |
|---|---|---|
| 방과 회원 | 기존 RoomProvider의 roomId, memberId, roomSeq | 가입·퇴장·접속·핀 이벤트. 지도 핀 ID를 방문 ID로 쓰지 않는다 |
| 일정 | PlanStore의 planId, dayId, stopId와 버전 | HTTP로 읽은 확정 데이터. 주마다 읽은 revision과 dirty 여부 기록. React key는 stopId |
| 사용자 시점 | 탭마다 activeDayId, selectedStopId, weekStart, scrollAnchor, sheetState, viewport | 내 스크롤·탭·키보드·지도 선택. URL에는 planId와 dayId만 허용하고 초대 토큰은 가입 직후 제거한다 |
| 작업 중 입력 | 탭별 opId, 원본 값, 편집 초안, 임대 증명 | 낙관적 변경은 확정 데이터 위에 별도 표시. 민감한 입력과 임대 토큰은 로컬 영구 저장소·분석 이벤트에서 제외 |
| 협업 표시 | PresenceStore의 memberId별 좌표·포커스·수신 시각 | 커서 레이어와 참여자 목록만 구독한다. 상대의 좌표가 내 선택 날짜·줌·스크롤을 바꾸지 않는다 |

**S31에서 서연을 누른 경우**. 유효 임대가 있으면 ‘경기전 편집 중’, 없으면 VISIT·DRAG의 방문명, DAY·MAP의 ‘2일차 지도 보는 중’, 마지막으로 ‘접속 중’을 표시한다. 다른 날짜의 사용자는 참여자 목록에서 확인한다. 내가 직접 ‘보는 곳으로 이동’을 눌러야 해당 주를 읽고 행에 한 번 초점을 맞춘다. 상대가 이동해도 계속 따라가지 않는다. 대상이 사라지면 원래 시점을 유지하고 짧게 알린다. 읽기 중에는 임대를 잡지 않는다.

**포커스 전송**. 날짜 경계가 안정된 뒤 DAY, 지도를 눌렀을 때 MAP, 방문 선택 때 VISIT, 드래그 시작 때 원본 방문의 DRAG를 보낸다. 놓기 전의 가상 목적지에는 아직 그 방문이 없다. 취소하면 원본 VISIT, 확정 후 새 dayId와 VISIT를 전송한다. 탭 숨김·개인 대화·이탈 시 CLEAR를 보낸다. 문서가 보이고 포커스를 가진 탭만 5초마다 갱신한다. 실제 입력과 갱신은 payload의 refresh로 구별한다. 다른 기기에서 새 입력이 오면 이전 탭의 갱신은 서버가 무시한다. 키보드 포커스로도 동일하게 동작한다.

## 7. 구현 순서와 호출 예시

### 7.0 다시 열기와 초대 만료

- 웹과 모바일 S40 ‘내 플랜’에서 **함께 편집 중**을 먼저 보여 준다. 혼자 만든 여행도 포함한다. 사본을 저장하지 않았어도 제목·날짜·최근 수정 시각을 누르면 원본을 연다. 여행이 끝나면 ‘지난 여행’으로 분류하되 편집은 유지한다.
- 공동 원본은 변경마다 서버에 반영한다. ‘저장 중’ → ‘변경사항 반영됨’은 HTTP 확인 뒤 표시한다. 별도의 저장 버튼은 ‘개인 사본 저장’으로 구분한다. 사본 탭은 당시 일정과 일기용이다.
- 초대 화면에만 ‘이 링크는 72시간 동안 유효해요’와 한국 시간 만료 시각을 보여 준다. 새 사용자의 만료 링크는 재발급 안내, 기존 참여자는 로그인 후 원본 목록으로 이동한다. 초대 재발급과 참여자 제거는 별개 동작이다.
- 플래너용 방 상세와 가입은 `X-Onmaru-Planner: 1`을 사용한다. 방 expiresAt이 null이면 날짜 변환도 카운트다운도 하지 않는다. 초대·임대까지 무기한으로 해석하지 않는다. [BE 1.1절](journey-planner-be.md)의 배포 조건을 따른다.

### 7.1 최초 진입부터 첫 공동 편집까지

1. 로그인 후 `GET /api/v1/me/trip-plans` 또는 초대 가입으로 roomId를 확보한다. 새 여행은 여행 날짜와 제목을 먼저 입력받고 확인 시에만 방을 만든다. 방 생성 성공·초안 생성 실패 시 기존 방에서 이어간다.
2. 방 상세와 `findRoomPlan`을 읽는다. 초안 404라면 OWNER에게만 `createPlan`을 제공한다. MEMBER는 대기하고 PLAN_HEAD나 변경 알림에서 planId를 발견하면 재조회한다. 화면의 빈 일정과 서버의 초안 미생성을 구별한다.
3. 소켓에 리스너를 등록하고 WELCOME과 PLAN_READY를 기다린다. 준비 성공 후 `readPlan`과 `listLeases`를 병렬 호출한다. 5초간 READY가 없으면 읽기 전용으로 안내한다. `lastSeq`, `planRevision`, 페이지 조회용 `cursor`와 지도 포인터는 서로 다른 값이다.
4. 전체 summary에서 선택 일자를 정한다. URL의 유효 dayId → 여행 중이면 한국 기준 오늘 → 첫날 순이다. 처음 연 주만 렌더하고 경계에서 다음 주를 미리 읽는다. 이전 주는 summary에서 해당 주 첫 dayId를 찾아 anchorDayId로 조회한다.
5. 7→8일차로 스크롤하면 밑줄과 경로 강조만 바꾼다. 탭으로 8일차를 선택한 경우에만 지도 맞춤을 실행한다. 로딩 중에는 기존 목록을 유지한다. 네트워크 실패는 경계에서 재시도한다. 이동할 주를 읽기 전에는 그곳으로 드롭하지 않는다.

### 7.2 변경 유실 방지

`head`는 알림으로 인지한 최고 버전, `covered`는 변경 목록을 끊김 없이 확인한 마지막 버전이다. 각 주의 `loadedAt`은 실제 그 주를 읽은 버전이다. 세 값을 분리해야 2주차를 보고 있을 때 1주차 데이터가 사라지지 않는다.

- 41에서 43이 먼저 오면 `listChanges(after=41)`를 한 번 시작한다. hasMore이면 throughRevision으로 이어 읽는다. 날짜별 최신 변경 번호를 기록하고 metaChanged면 전체 summary를 무효화한다. 새 알림은 목표 head만 높인다.
- 현재 보고 있는 주와 드래그 양쪽 날짜를 다시 읽는다. 미조회 주는 dirty로 남긴다. 해당 주가 필요해질 때 한 번 갱신한다. 새 페이지가 45라 해도 아직 확인하지 않은 44~45의 다른 주 변경을 건너뛰지 않는다.
- `PAGE_STALE`은 오래된 페이지 커서를 버리고 dayId로 재조회한다. `RESYNC_REQUIRED`는 기존 페이지 캐시를 무효화하고 최신 summary와 현재 주를 함께 받은 뒤 그 응답 버전을 새 covered로 잡는다. 늦게 도착한 이전 연결 응답은 폐기한다.
- 내 HTTP 영수증보다 새 조회가 먼저 오면 기존 stopId 또는 opId의 알림으로 동일 변경을 두 번 그리지 않는다. 새 방문의 clientId 대응을 모르면 임시 행을 별도 ‘추가 확인 중’ 상태로 접고 영수증을 같은 키로 회수한다. 결과가 확정될 때까지 중복 저장을 막는다.

### 7.3 FE·BE가 함께 실행할 시나리오

[examples.json](planner-draft/examples.json)의 C1.before를 초기 응답으로 사용하고, preview.response를 미리보기로 보여 준다. C1.request를 확정하면 C1.response와 ws의 PLAN_CHANGED를 순서 바꿔 전달한다. 재조회는 C1.after로 바꾼다. C2·C3는 매번 초기화한다. 샘플 ID는 테스트 전용이다.

| 케이스 | 실제 조작과 장애 주입 | 통과 조건 |
|---|---|---|
| C7 커서 변경분 | A 좌표 수신 → B만 이동 → A 퇴장. 이동 직후 50ms 안에 포인터가 나가는 경우도 실행 | B만 움직일 때 A 유지, A가 나가면 A만 삭제. 누락 시 3초 안에 제거. 방문 행 재렌더 0회 |
| C8 날짜 독립성 | A는 1일차, B는 8일차. B가 방문 선택 후 A가 같은 장소를 다른 날에 추가 | A의 달력·지도 중심 불변. 두 stopId가 달라야 한다. B가 직접 눌러야 A의 날짜로 이동 |
| C9 독립·동일 일자 쓰기 | 같은 baseRevision으로 서로 다른 날에 추가, 초기화 후 같은 빈 날에 동시 추가 | 전자는 둘 다 확정, 후자는 1건 성공과 409 한 건. 새 이웃·시각 확인 후 새 키로 추가 |
| C10 기간 변경 | 1월 16~17일을 23~24일로 이동한 경우와 16일로 단축한 경우를 별도 실행 | shift는 두 dayId와 방문 유지. resize는 17일 삭제 확인 필요. 확인 도중 상대가 편집하면 삭제 거절 |
| C11 미리보기 경합 | 둘째 날로 이동 미리보기를 띄운 직후 B가 남부시장을 20분 연장 | 미리보기는 버전 증가 0회. 확정은 409, 재검토에 11:10~12:10 표시 |
| C12 새 탭·재접속 | 같은 회원이 네 번째 탭을 열고 다른 탭을 닫는다. 이전 연결의 종료 콜백을 지연한다 | 계정 1명, 연결 최대 3개. 교체된 탭의 재접속 반복 0건. 새 탭에 이전 임대 증명 전송 금지 |
| C13 초대 만료 | 초대 발급 후 72시간 정각에 미가입자와 기존 참여자가 접속하고, 90일 뒤 재로그인 | 신규 가입만 거절. 기존 회원은 사본 저장 없이 같은 planId·dayId 재편집 가능. 지도 전용 방만 만료 |
| C13a 권한 회수 | 저장 응답 유실 후 원본 권한을 잃고 동일 키로 재시도 | 본인 보관 영수증만 재생. 원본 편집·구독 중단, 타인의 사본 노출 0건 |
| C14 추천·메모 | 추천 3곳 중 2곳만 선택하고 하나를 유효하지 않은 장소로 바꾼다 | 전체 실패 후 입력 보존. 수정 후 2곳만 추가하고 팀 화면에 개인 대화·선택하지 않은 후보 노출 0건 |
| C15 긴 여행 | 60일·300방문, 앞쪽 원격 삽입과 56→57일차 이동, 마지막 날 빈 일정 | 보고 있던 행의 위치 유지. 최종 주 4일 표시. 저장본과 전체 요약에 누락 없음 |
| C16 미정값 | 위치 없는 직접 장소 0원과 비용 미입력 방문을 추가하고 이동 시간을 미정으로 둔다 | 입력 1곳, 합계 0원, 이동 미정 1구간. 임의 0분 계산·경로 연결·자동 알림 없음 |

## 8. 두 팀이 결정할 항목과 작업 분담

다음은 협의용 기본안이다. 제품 결정과 구현 완료를 구분한다.

| 결정할 질문 | 권장안 | FE가 준비할 것 | BE가 보장할 것 |
|---|---|---|---|
| 하루를 누가 바꾸나 | 개인별 선택, 공동 일정 하나 | 선택 출처와 스크롤 복구, 화면 공유는 명시적 이동만 | dayId 안정성, 주 단위 조회, 포커스와 쓰기 분리 |
| 시간은 고정인가 | 명시적 고정과 자동 계산 구분. 바뀌는 시각은 제출 전 안내 | 고정 표시·미정 구간·시각 차이·취소 | 미리보기와 쓰기의 계산 함수 공유, 24시 초과 거절 |
| 편집 중인 장소를 옮겨도 되나 | 상세·메모는 임대, 드래그는 놓을 때 버전 검증 | 편집 중 이름, 임대 만료 시 초안 복사 | 30초 임대와 서버 시각, 영향받은 방문 검사 |
| 기간 단축·복원·삭제는 어디까지 허용하나 | 기간 단축은 OWNER 확인. 최초 추천 복원은 보류 | 영향 날짜·방문·메모 수 제시. S35 복원 버튼 숨김 | 변경 기록 조회와 기준본 복원을 분리. 재승인 없는 삭제 0건 |
| 저장은 누구에게 남나 | 공동 원본 편집 기한 없음, 초대만 72시간 | 편집 가능한 원본과 보관 시점 구분, 팀 메모 포함 고지 | 회원만 원본 편집, 본인만 사본 읽기, 동시 교체 충돌 처리 |
| 출시 규모는 어디까지인가 | 1~60일·300방문 제안. 20명은 기존 방 상한 | 긴 여행·언어별 줄바꿈·빈 날·키보드 이동 | 서버 상한·오류 코드·부하 실험 결과로 상한 재검토 |
| 출시를 미룰 기능은 무엇인가 | 기본 일정 복원, 푸시, 보관본 재편집, 일기 과금 정책 승인 전 숨김 | 불가능한 동작을 성공으로 표시하지 않는다 | 미지원 기능과 별도 계약 명시. 보관본 읽기는 계속 제공 |

**개발 순서**

1. 계약과 목업을 먼저 맞춘다. FE는 readPlan·previewPlan·editPlan·409용 모의 응답과 두 탭 재현 페이지를 만든다. BE는 공통 시드와 시간 계산기, 잠금·중복 요청 통합 테스트를 준비한다. 같은 C1~3 결과가 첫 합류 조건이다.
2. 방 입장부터 저장까지 얇게 연결한다. 초대·빈 일정·방문 추가·날짜 이동·검토·개인 보관을 두 브라우저에서 끝낸다. 성공 후 창을 모두 닫고 저장본을 다시 연다.
3. 커서·포커스·임대와 네트워크 단절을 연결한다. C4~5·C7~13을 통과하고 구버전 지도 사용자가 같은 방에 있어도 기존 핀이 유지되는지 확인한다.
4. 장기 일정과 온이·온기·PDF를 붙인다. C6·C14~16을 실행하고 아래 실험에서 정합성이 깨진 최적화는 채택하지 않는다.

## 9. 포트폴리오에서 같은 문제를 각자 증명하는 법

| 공동 실험 | FE가 보여 줄 근거 | BE가 보여 줄 근거 | 두 팀의 합격 기준 |
|---|---|---|---|
| 참여자 20명 중 1명이 지도 조작과 일정 편집을 병행 | 전체 구독과 커서 전용 구독의 Profiler 커밋·프레임 p95, 좌표 지움 누락 수 | 입력·병합·실제 전송 수, 바이트, 연결별 큐 깊이와 커밋→발행 p95 | 20명 × 10Hz × 60초의 12,000건은 입력 계획량이다. 실제 수신 수 별기. 편집 이벤트 유실 0, 커서 때문에 방문 행 커밋 0 |
| 두 사람이 날짜 사이로 이동 | 낙관적 행 반영 시간, 충돌 후 입력 보존, 최종 순서 비교 영상 | 동일 날짜와 독립 날짜별 성공·409·잠금 대기 p95, 동일 opId 20회 후 DB 행 수 | 같은 키로 사용자 동작 1회, 제3자의 변경 유실 0건. C1~3 결과 일치 |
| 60일에서 7일만 먼저 읽기 | 첫 목록·지도 준비 시간, 전송량, LCP, 스크롤 점프 | 전체 조회와 7일 조회의 SQL 수, 반환 행·응답 바이트, 실행 계획과 p95 | 총계와 전체 보관본 일치. 날짜 이동이 잦아 늘어난 요청 수도 함께 공개 |
| 연결 복구 | 유실 주입부터 화면 수렴까지, 중복 토스트·잔상 수 | 미발행 이벤트 최고 대기, 재전송·전체 재조회 비율 | C3/C12 통과 후 정상·지연·오프라인을 따로 보고한다 |

한 번의 실험에는 가설 하나만 둔다. 예를 들어 커서 병합의 효과를 볼 때 FE 구독 방식은 고정한다. 개인별 결과표는 `commit / 환경 / 시드 / 표본 수 / 기준값 / 변경값 / 실패 수 / 비용 / 채택 이유`로 남긴다. 공동 시연은 두 브라우저가 같은 opId를 어떻게 다뤘는지 한 화면에 보여 준다. FE는 사용자의 계획을 보존한 과정을, BE는 한 요청의 DB 변경이 한 번만 남는 근거를 담당한다. SQL 실험 수치를 브라우저 처리량으로 소개하지 않는다.

<a id="viewport-fe"></a>

## 10. 지도에서 둘째 날에 갈 곳을 찾고 비용까지 확인하기

**사용자가 얻는 결과**. 남부시장을 둘러본 뒤 갈 만한 한옥을 찾는다. 지도를 움직일 때마다 보고 있던 일정과 동료의 위치가 사라지지 않는다. 장소를 담기 전에 도착 시각과 비용을 확인하고, 담은 후에는 같은 장소를 다시 검색하지 않아도 된다. [BE 공간 조회와 비교 실험](journey-planner-be.md#viewport-be)은 이 흐름의 조회 비용을 줄이는 작업이다.

### 10.1 기존 화면에 넣을 동작

| 흐름 | 웹 | 모바일 |
|---|---|---|
| S01A → S01D | 2일차를 선택하고 지도 우측 상단 도구에서 ‘주변 장소’를 연다. 왼쪽 일정은 유지한다. | 시트를 내린 높이를 기억한다. 지도 도구 한 곳에서만 연다. |
| S01D → S01E | 묶음은 개수, 개별 장소는 이름을 보여 준다. 선택한 장소만 상세와 ‘2일차에 담기’를 연다. | 화면을 가리는 시트·헤더를 제외한 영역에 선택 장소가 들어오도록 한다. 장소를 탭하면 기존 시트를 상세로 바꾼다. |
| S01E → S02~07C | 남부시장 다음에 넣었을 때 출발·도착·체류·지출 차이를 보여 준다. 동료가 시간을 고치면 확정 전에 재검토한다. | 뒤로 가면 지도 중심·줌·필터·선택 날짜·스크롤을 복원한다. 확정 후 새 방문으로 이동하고 실행 취소를 제공한다. |
| S01B | 온기를 켜면 기존 경로가 읽히는 농도로 표시하고 집계 지역·기준일을 남긴다. | ‘지도를 축소하면 주변 온기가 더 잘 보여요’를 한 번 안내한다. 강제로 줌을 바꾸지 않는다. |

**일정과 겹치는 핀**. 공개 장소의 키는 `placeId`, 방문 키는 `stopId`, 동료는 회원 ID다. 같은 장소가 이미 일정에 있으면 일정 번호를 위에 두고 상세에서 ‘이미 1일차에 방문 · 2일차에도 담기’를 선택할 수 있게 한다. 경로와 커서는 공개 마커 60개 제한에 포함하지 않는다. H3는 집계 방법이므로 일반 화면에 육각형을 추가할 필요가 없다.

**비용 요약과 필터 제안**. 웹에서는 선택한 날의 기존 요약 줄, 모바일에서는 시트를 올렸을 때 같은 줄을 쓴다. 예를 들어 ‘2일차 · 10,000원 / 30,000원 · 1곳 미입력’을 누르면 ‘입력 기준 20,000원 남음’과 전체·입력 완료·미입력 필터를 연다. 초과 시 ‘5,000원 초과’로 쓴다. 모바일에 별도 고정 패널을 두지 않는다.

- 처음에는 해당 탭에서만 `(planId,dayId)`별로 가정한 하루 한도를 둔다. 한도가 없으면 입력 합계와 입력한 곳 수만 보여 준다. 로그아웃·권한 회수 때 지운다. 공유 지출은 현재 날짜의 확정 방문에서 계산하고, 미리보기 금액은 별도로 표시한다. `costKrw = 0`은 입력 1건, `null`은 미입력이다. 하루 데이터가 덜 왔으면 계산 중으로 둔다.
- 필터는 비용 상세의 방문 목록에만 적용한다. 비용 미입력, 위치 미정 방문도 여기서 수정할 수 있다. 경로 순번과 전체 합계는 유지한다. 공동 편집으로 방문이 이동하면 원래 날과 새 날을 함께 갱신한다.
- 현재 지도 정보 API에는 방문 예상 가격이 없다. ‘잔액 안에서 갈 수 있는 주변 장소’는 보류한다. 이후 1인 기준 가격·통화·출처·기준일·미상 규칙이 합의되면 BE가 공개 가격 구간과 미상 포함 여부를 집계 전에 적용한다. 사용자 잔액과 planId를 공개 조회에 보내지 않는다.

### 10.2 기존 코드에서 먼저 고칠 세 곳

| 확인한 코드 | 관찰 | 바꿀 동작 |
|---|---|---|
| [렌더 모드](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/domain/viewportRenderMode.ts)와 [조회 함수](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/services/infoMap.service.ts#L86-L150) | FE는 6까지 개별 장소를 원하고 BE는 6부터 묶는다. preferPlaces이면 5·6을 4로 요청하고, 계속 묶이면 4분할을 두 번 반복한다. | 실제 레벨을 그대로 보낸다. 응답의 renderMode와 각 item.type을 따른다. 한 번 멈출 때 최초 조회 최대 1건. 묶음을 눌렀을 때만 다음 범위를 조회한다. |
| [이동 임계값](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/domain/viewportRefreshPolicy.ts)과 [재사용 조건](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/hooks/useInfoMapData.ts#L15-L64) | 줌 변화가 없으면 최소 1,200m 이동이 필요해 확대 상태에서 화면 밖으로 나가도 조회가 늦을 수 있다. 각 변 25% 확장 후 받은 폭의 20%씩을 빼면 유효 폭이 원래의 90%다. | 150ms 안정화 후 실제 보이는 범위와 수신 범위를 비교한다. 같은 요청 중복 제거와 포함 범위 재사용을 따로 검사한다. |
| [마커 갱신](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/components/ViewportOverlays.tsx#L180-L246) | 같은 키의 중심이 바뀌면 내용과 클릭 동작은 갱신하지만 해당 분기에 위치 갱신이 없다. | 좌표가 바뀌면 setPosition으로 옮긴다. 동일 키·동일 표시 내용은 그대로 두고 사라진 키만 제거한다. 선택한 장소 상세는 별도 상태로 유지한다. |

**호출 수 재현**. [고정 버전 실험](planner-draft/viewport_probe.mjs)은 FE 소스의 체크섬을 확인한 뒤 네트워크와 분류 정규화만 모의 함수로 교체한다. Node 22.20.0에서 아래와 같이 실행했다. 로컬 FE 저장소에 해당 커밋이 있어야 한다.

```sh
probe=$(mktemp)
git -C "$FE_REPO" show 50e7993c28317af464d5b7db3c1f9cb35bbca8fb:src/features/map/services/infoMap.service.ts > "$probe"
node docs/planning/map-collab/planner-draft/viewport_probe.mjs "$probe"
rm -f "$probe"
```

| 응답 조건 | 레벨 5 | 레벨 6 | 레벨 7 |
|---|---:|---:|---:|
| 첫 응답 PLACE | 1 | 1 | 1 |
| 모든 단계가 같은 스냅샷의 CLUSTER | 21 | 21 | 1 |
| 변경 후 목표, 정상 요청 기준 | ≤1 | ≤1 | ≤1 |

21회는 최초 1회와 하위 4회, 16회의 합이다. 빈 items로 분기만 재현했다. 클라이언트 내부 재시도와 운영 지연 시간은 측정하지 않았다. 변경 후에는 FE 테스트에서 동일 목을 새 함수에 주입해 목표를 확인한다. 단순히 호출 수를 줄이면서 개별 장소에 도달할 길을 없애지 않도록 C18을 함께 통과시킨다.

### 10.3 조회 상태와 실시간 편집을 분리하는 규칙

1. **조회 시작**. 지도 이동 종료, 줌·분류·지역·언어 변경, 명시적 재시도만 조회를 예약한다. 시트 애니메이션은 끝난 뒤 한 번만 평가한다. 스크롤에 따른 날짜 변경, 커서 수신, 비용 필터 조작은 요청을 만들지 않는다. 날짜 탭으로 지도가 실제 이동할 때는 최종 범위만 평가한다.
2. **범위 재사용**. 첫 적용은 실제 보이는 bbox로 정확히 1회 조회한다. 후속 실험에서만 저밀도 PLACE 화면에 각 변 25% 확장을 허용한다. 같은 스냅샷·분류·지역·언어·레벨·limit, COMPLETE, PLACE이며 받은 범위에서 각 변 10%를 제외한 구역에 새 화면이 포함될 때만 좌표로 잘라 재사용한다. 유효 폭은 120%다. 화면 가장자리에서 잘린 범위는 실제 servedBbox를 쓴다. 같은 범위의 중복 요청은 병합한다.
3. **개수 표시**. 확장 범위에서 묶음이 오면 묶음의 위치만으로 실제 화면 안 장소 수를 알 수 없다. 전체 건수를 숨기고 다음 이동부터 정확한 범위로 요청한다. PARTIAL은 ‘일부만 표시’, STALE은 ‘이전 정보’로 안내한다. [최근 장소 500개 보관소](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/application/mergePlaceViewportItems.ts)는 상세 재방문에만 활용하고 이번 응답의 항목과 섞지 않는다.
4. **경합 처리**. 입력이 바뀌는 즉시 세대 번호를 증가시키고 이전 대기를 취소한다. 캐시 사용으로 조기 종료하는 경우도 같다. 성공·오류·로딩 해제 모두 현재 세대와 요청 키가 맞을 때만 반영한다. 키는 조회 범위, 레벨, 필터, 언어, limit, snapshotId를 포함한다. 현재 조회 함수는 snapshotId를 전송하지 않는다. [BE 9.1절](journey-planner-be.md#viewport-be)의 공개본 만료 테스트를 통과한 뒤 연속 조회에 ID를 붙인다. SNAPSHOT_EXPIRED는 이전 결과를 비우고 최신본으로 1회 복구한다. 중단과 409를 일반 재시도에 포함하지 않는다. 네트워크 재시도는 한 계층에서만 담당하고 최초 요청과 별도 집계한다.
5. **좁혀 보기**. 묶음은 bounds 또는 targetZoomLevel로 이동한다. 이미 최대 확대이거나 같은 위치가 겹치면 `/api/v1/map/info/places`에 같은 분류·지역·언어·공개본과 작은 유효 bbox를 보내 ‘이 주변 장소’를 cursor로 읽는다. 같은 사각형 속 다른 셀의 장소도 포함될 수 있으므로 특정 묶음의 정확한 명단으로 표기하지 않는다.
6. **플랜 반영**. 담기를 누른 시점의 dayId와 이웃을 고정한다. 새 미리보기를 열면 이전 preview 결과를 폐기한다. 편집 요청을 보낸 후에 화면을 닫아도 처리 결과를 opId로 확인한다. 지도 조회 실패로 성공한 일정 변경을 되돌리지 않는다.

### 10.4 FE·BE 공동 인수 테스트와 포트폴리오

| 번호 | 재생할 상황 | 합격 조건 |
|---|---|---|
| C17 | 레벨 6에서 한옥 → 카페 → 한옥, 응답은 역순 도착 | 마지막 필터와 범위만 반영. 첫 요청의 오류·로딩 잔상 0 |
| C18 | 61곳 밀집, 같은 좌표 2곳, 같은 셀 중심 이동 | 최초 자동 조회 ≤1회, 공개 항목 ≤60개. 확대 반복 없이 두 장소 각각 선택 가능. 중심·개수·클릭 영역 일치 |
| C19 | 화면 폭 5%씩 20번 이동, 확대 상태에서 1,200m 미만 이동으로 수신 범위 이탈 | 범위 밖에서는 조회. COMPLETE인 원 좌표의 화면 내 집합과 기준 집합 일치. 부분 집계로 전체 건수 추정 0 |
| C20 | 장소 0원·10,000원·미입력, 한도 30,000원. 동료가 10,000원 방문을 다른 날로 이동 | 최초 입력 2/3곳, 잔액 20,000원. 이동 후 입력 1/2곳, 잔액 30,000원. 같은 지도 범위 재조회 0 |
| C21 | 공개본 교체 직후 409와 둘째 날 편집 409를 동시에 주입 | 지도는 새 공개본으로 한 번만 복구. 일정은 입력을 보존해 재검토. 자동 확정 0 |
| C22 | 두 브라우저에서 A는 지도 이동, B는 커서 이동·장소 추가, A는 온기 전환 | 서로의 지도 중심 유지. 커서로 인한 공개 조회 0, 중복 방문 0, 온기 실패 시 일정 편집 가능 |

**시연과 측정**. 개발용 표시창은 별도 플래그로 켠다. 현재 레벨, 실제 응답 모드, 요청·취소·폐기 수, 표시한 장소·묶음 수, 마커 생성·이동·제거 수만 보여 준다. 화면 녹화에서 지도 조작 종료부터 최신 마커를 반영한 다음 프레임까지의 p50/p95와 React Profiler의 일정 목록 커밋 수를 기록한다. 최초 진입 LCP와 반복 이동의 지연 시간을 분리한다. 실험 순서는 기존 FE + A → 요청 수정 FE + A → 같은 FE + B/C다. 같은 경로·기기·네트워크에서 요청 억제 효과와 집계 변경 효과를 구분하고, 사용자가 특정 장소를 담기까지 걸린 시간과 탭 수도 함께 비교한다.

