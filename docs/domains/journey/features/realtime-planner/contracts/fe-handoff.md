# 온마루 여행 플래너 개발 인수인계 · #1008

[웹](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-5) · [모바일](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1623) · [전체 흐름](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2)

## FE에 전달할 프롬프트

> 온마루 웹과 모바일에서 동행 두 명이 같은 여행을 편집하다 연결이 끊겨도 같은 일정으로 돌아오는 경험을 만들어 주세요. 첫 범위는 날짜 선택 → 장소 검색 → 방문 시간 확인 → 담기 → 내 목록과 지도, 동행 화면 반영입니다. 지도 커서와 내 스크롤은 서로 독립적으로 유지하세요. 통합 OpenAPI로 타입을 만들고 WS 스키마와 예시로 중복·역순·누락·응답 지연을 재현하세요. 미구현 API는 테스트 어댑터에서만 재생하고 실제 장소처럼 노출하지 마세요. 구현 방식은 팀에서 결정하세요. 최적화 전후 같은 여정으로 입력 반응, 불필요한 렌더, 동행 반영 지연을 재고 어떤 선택이 어떤 비용을 줄였는지 보여 주세요.

## 무엇을 열어야 하나

압축을 풀고 [Swagger](swagger.html)의 첫 문서를 연다. 0.9.2-draft 41개(HTTP 40개와 WS 1개) 작업은 검토용이고 실행은 꺼져 있다. [통합 JSON](planner-room.openapi.json)이 타입 원본이다. 하위 0.3 문서는 일정 부분만 포함한다. [WS](planner-room.ws.schema.json)와 [재생 사례](examples.json)는 별도다. [요청 예시](api-and-data-contracts.md)는 검색·직접 입력·저장의 기준이다.

|화면|연결|런타임 상태|
|---|---|---|
|초대·동행|createMapRoom → issueMapRoomInvite → joinMapRoomByInvite|방 생성 및 초대 재발급 응답의 invite.inviteId로 철회한다. 토큰을 식별자로 사용하지 않는다|
|S01·17·18|findRoomPlan → 없을 때만 createPlan → readPlan|생성 시 PLANNER 전환. 생성 전 일반 방은 기존 만료 유지|
|S02·28 및 05B|getPlannerRegionCoverage → searchCatalogPlaces → previewPlan → editPlan|Spring 검색·저장·동행 조회 검증. searchLocalPlaces는 외부 확인 전용|
|S36·46|acquireLease → renewLease → editPlan 또는 saveMemo → releaseLease|30초 임대. 위치 변경은 dayId·stopId로 식별하고 위치 인덱스를 키로 쓰지 않는다|
|S21·23·40·41|reviewPlan → saveExport → listExports → getExport → requestDiary → getDiary → getDiaryArt|보관·버전 조회 연결. 기본 삽화 4종 포함. 생성기는 별도 연결|
|S48~50|지도 후보 → 온이 제안 → 사용자 선택 → 날짜 → previewPlan → editPlan|suggestPlanPlaces는 카탈로그 후보를 최대 5개 반환. askPlanner로 최대 3곳 추천, plannerHistory로 이어 보기|
|28·29 복구|readPlan, listChanges, 동일 opId 재확인|실제 HTTP와 WS 검증. 중복·누락은 명세대로 복구|

로그인 전에는 편집 요청과 소켓을 열지 않는다. 로그인 후 기존 초대와 선택 날짜를 다시 확인하고 사용자가 담기를 확정한다. 403이면 읽기 권한부터 재확인한다. 방에서 제거되면 기존 구독과 캐시를 지운다.

## FE·BE 공동 전송 규칙

1. 기본 경로는 /api/v1이다. 세션 쿠키와 변경 요청별 X-CSRF-TOKEN, 기존 방의 X-Onmaru-Planner 값 1은 OpenAPI를 따른다. 웹소켓은 같은 세션으로 /api/v1/map-rooms/{roomId}/ws?planner=1에 연결한다. 첫 연결과 재접속은 lastSeq 없이 시작한다. PLANNER 방은 planner=1이 필수다. WELCOME만으로 실시간 일정 준비 완료를 표시하지 않는다.
2. WELCOME은 지도 방, PLAN_READY는 일정의 기준이다. 소켓을 먼저 열고 알림을 모으며 readPlan으로 현재 주를 가져온다. planId 일치 확인 후 응답 revision보다 최신인 알림만 처리한다. room seq와 plan revision을 서로 비교하지 않는다.
3. PLAN_CHANGED는 데이터 재조회 신호다. 커밋된 Change만 싣는다. 예시 C1에서 HTTP 응답과 revision 42가 어느 순서로 와도 opId로 대기 항목을 한 번만 해제한다. 새 방문은 clientId와 stopId로 대응한다. 목록, POI, 이동선, 요약은 같은 확정 버전을 쓴다. 알림 자체로 적용 버전을 앞당기지 않는다.
4. 41에서 43을 먼저 받으면 GET /trip-plans/{planId}/changes?after=41&limit=100. hasMore이면 throughRevision을 다음 after로 사용한다. 42·43의 changedDayIds를 합치고 metaChanged이면 기간과 요약도 갱신한다. 누락·역행·이력 만료 시 현재 주를 다시 읽는다. 뒤늦은 42는 무시한다. PLAN_HEAD는 25초마다 마지막 누락을 확인한다. PLAN_LEASES_CHANGED는 임대 목록 재조회 신호다.
5. CURSOR는 지도 위 lat·lng만 전송하고 둘 다 null이면 지운다. CURSORS는 회원별 병합한다. PLAN_FOCUS는 DAY·MAP에 dayId, VISIT·DRAG에 dayId와 stopId, CLEAR에 둘 다 null이다. memberId는 서버에서 정한다. 다른 사람의 포커스가 내 선택 날짜를 바꾸지 않는다. 커서·포커스는 이벤트 원장에 저장하지 않는다.
6. 저장은 HTTP 전용이다. preview와 commands는 같은 입력을 사용한다. 응답이 없으면 같은 opId·본문으로 확인한다. 409면 최신 일정과 기존 입력을 함께 보여 주고 사용자가 수정한 새 요청만 새 ID로 보낸다. 422는 해당 입력을 고치고 429는 서버 대기 지시를 따른다. 실행 취소는 동행의 편집을 덮지 않도록 최신 버전 기준 새 명령으로 보낸다.

## 검증할 숫자

14일과 60일 여정, PC와 모바일을 나눠 같은 기기·네트워크에서 각 30회 이상 재현한다. 초기 LCP, 선택부터 표시까지 p95, 지도 커서 100회당 일정 행 커밋 수, 검색 한 번당 요청 수와 취소 수를 기록한다. 두 탭을 같은 테스트 프로세스에서 제어해 담기부터 상대 탭의 목록·POI 동시 표시까지 p95를 잰다. 단절 후 최종 revision 불일치·중복 stop은 0건이 통과 조건이다. 결과에는 표본 수와 실패도 포함한다.

## 커서와 참가자

단일 서버 기준 한 방은 20명, 회원당 최대 3개 연결이다. 4번째 연결은 가장 오래된 연결을 대체한다. 접속자 수는 memberId로 세고 자기 커서는 모든 탭에서 숨긴다. 80ms 동안 움직인 회원별 마지막 좌표 한 쌍을 CURSORS로 받는다. 정지한 회원은 목록에서 빠져도 그대로 두며 null 쌍이나 PRESENCE.online=false에 제거한다. 늦은 패킷으로 오프라인 회원을 다시 표시하지 않는다. 마지막으로 움직인 탭이 포인터를 지우거나 종료하면 좌표를 지운다. 재접속 직후 과거 좌표는 복원하지 않는다. 20명 중 본인 제외 19명이 모두 움직일 때 최대 19개를 표시한다. 참여자 이름을 병기하고 표시 색은 memberId 기준으로 고정한다.

## 전송 예산과 화면별 연결 · #1008

|화면|보낼 때|받을 때|실패 처리|
|---|---|---|---|
|S01 지도|방 세션 연결 후 포인터 이동을 최대 초당 15회로 합쳐 CURSOR 전송|CURSORS를 memberId별로 덮어쓰고 다음 프레임에 투영|지도 이탈·숨김 시 null 한 쌍. 연결 종료 시 지우고 대기 좌표 재생 금지|
|S01 날짜·S36 드래그|선택 변경 때 PLAN_FOCUS, 놓을 때만 HTTP commands|다른 회원의 위치만 표시|임대 실패 시 읽기 상태로 복귀. PLAN_READY 없는 서버에는 보내지 않음|
|S02·05B 탐색|HTTP 검색, 250ms 입력 대기, 10개씩 3페이지|같은 날짜·조건의 최신 요청만 표시|지도 이동·지역 변경 시 이전 응답 무시. 한옥·음식점·카페·숙소 분리|
|S46 메모·S49 제안|확정 버튼으로만 HTTP 변경|알림 후 변경 날짜 재조회|개인 대화와 미확정 추천은 공동 소켓 전송 금지|
|S23 저장 검토|미확정 요청 종료 후 review → export|저장된 개인 버전 ID 확인|응답 지연과 충돌을 구분하고 중복 저장 방지|

예산은 측정 전 합의 제안이다. 동일 지역 RTT 50ms 이하, 방 20명에서 포인터 입력부터 다른 브라우저 표시까지 p95 200ms 이하, p99 350ms 이하를 목표로 한다. 한 테스트 실행기가 두 탭을 함께 기록한다. 다른 기기의 performance.now 값을 직접 빼지 않는다. 80ms는 서버 묶음 주기이며 최대 지연 보장이 아니다. 1초간 무응답이면 커서를 흐리게 하고 3초 후 숨기는 것은 FE 정책 제안이다. 일정 변경은 커서처럼 버리지 않는다.

기존 지도 연결 예시는 wss://{host}/api/v1/map-rooms/{roomId}/ws 이다. 플랜으로 전환하면 기존 소켓을 닫고 ?planner=1로 다시 연결한다. 지도 메시지 예시를 아래에 둔다.

```json
{"v":1,"type":"CURSOR","payload":{"lat":35.8155,"lng":127.1535}}
```

개발용 전국 조회는 GET /api/v1/planner/places/overview?level=3&category=ALL 또는 level=4를 사용한다. cells의 id는 H3 문자열, lat·lng는 셀 중심, count는 셀 전체 건수다. 지도 SDK 줌 번호와 H3 해상도는 별개다. 중심은 실제 방문지가 아니므로 누르면 확대만 한다. 상세에서는 POST /api/v1/planner/places/catalog/search로 NEARBY를 보낸다. getPlannerOverview를 참조한다.

## 개발 환경 확인

Spring /v3/api-docs와 비교해 40개 HTTP 메서드·경로를 확인했다. 세부 DTO는 정적 계약을 기준으로 대조 중이다. 로컬 미리보기는 인증·DB가 없는 문서용 서버다. 로그인, CSRF, 실제 초대는 스테이징 확인이 필요하다.

- POST /api/v1/trip-plans/{planId}/suggestions 요청은 dayId와 search 두 필드다. search는 catalog/search와 같다. data.items의 후보 중 사용자가 선택한 placeId, catalogRevisionId만 addVisit으로 보낸다. 해당 날짜에 이미 방문하는 곳은 제외한다. 첫 검색 페이지에서 5곳보다 적게 나올 수 있다. 자동 저장하지 않는다.
- 카카오 결과는 확인 링크만 제공한다. 키가 없으면 503으로 처리하며 자체 검색과 직접 입력을 계속 제공한다. 같은 요청을 초당 2회 이상 반복하지 않는다.
- 같은 opId를 재시도할 때 본문 필드 순서도 유지한다. 임대는 30초이며 10초 간격으로 갱신한다. PLAN_LEASES_CHANGED 수신 시 다시 조회하고 만료 시에도 조회한다. 갱신 실패 시 변경 확정을 멈춘다.
- 일기 생성기 미설정 시 503이다. 생성 중에는 작업 ID로 상태를 확인한다. 생성 실패와 만료 시 월 3회 중 예약분만 돌려준다. 개인 저장본은 그대로 남는다.

## Docker 연동 후 FE 확인 사항

- 방 생성과 초대 발급 응답에 invite.inviteId가 추가됐다. token은 가입 요청에만 사용한다. 화면에서 탈퇴·강퇴·방 종료 후 재접속은 서버의 멤버십 확인부터 시작한다.
- CURSORS는 여러 서버에서 들어올 수 있다. 수신할 때마다 전체 목록을 교체하면 다른 서버의 커서가 사라진다. memberId 기준으로 합치고 3초 이상 수신이 없으면 화면에서 숨긴다. 초당 최대 15회, 변경 좌표만 전송한다. 움직임이 멈췄을 때 3초 후 숨기는 정책은 FE 제안이다.
- 80ms 간격으로 배치를 만든다. 입력부터 상대 브라우저 표시까지 p95 200ms·p99 350ms는 목표이며 로컬 소켓 도착 실측과 구분한다.
- 장애 중 저장 응답이 성공하면 같은 내용을 다시 생성하지 않는다. HTTP changes로 누락을 보충하고 나중에 중복된 알림이 도착하면 확정한 revision 이하는 무시한다.
- 장소 검색과 카카오 응답은 data 래퍼가 없다. 카카오 결과는 확인용이다. 직접 입력을 택하면 사용자 지정 이름과 직접 지정한 좌표를 사용한다.

## 온이 대화와 일정 확정 · 0.8

- 현재 플랜에서 GET /api/v1/trip-plans/{planId}/conversations 호출. 기본은 대화별 마지막 성공 질문, threadId를 넣으면 해당 대화의 성공 기록이다. 최신순 20건, nextCursor 문자열을 그대로 before에 넣고 null이면 끝낸다.
- 새 대화마다 threadId UUID를 한 번 만들고 POST /api/v1/trip-plans/{planId}/conversations/{threadId}/messages 로 opId UUID, dayId UUID, question(공백 제외 후 1~500자), search(CatalogQuery)를 보낸다. 세션과 CSRF가 필요하다. 질문에 민감정보를 입력하지 않도록 안내한다.
- 응답 data.answer는 설명, data.items만 선택 가능한 장소다. 날짜를 바꾸면 최신 일정으로 다시 미리 보기한다. 기존 addVisit에 placeId와 catalogRevisionId를 전달한다. 편집용 opId는 새로 발급한다. 확인 전까지 동행의 화면에 표시하지 않는다.
- 네트워크 단절 시 원문과 opId를 유지한다. TURN_PENDING이면 잠시 후 재확인, TURN_FAILED면 사용자가 다시 시도할 때 새 opId를 만든다. 429면 1분간 자동 재전송을 멈춘다. 422 NO_CANDIDATES면 지역·검색어 변경, 502/503이면 장소 검색을 계속할 수 있게 한다. AI에 직접 접속하지 않는다.

## S41B · 온이의 상상 일기 0.9

- 기존 requestDiary로 한 번 생성하고 getDiary로 상태를 확인한다. SUCCEEDED일 때 result 배열 순서가 장 순서다. 페이지를 넘길 때 다시 생성하지 않는다.
- 웹은 왼쪽 4:3 삽화, 오른쪽 제목과 세 문단으로 펼친다. 모바일은 삽화 다음에 제목과 본문을 배치한다. 본문은 일반 텍스트로 렌더링하고 빈 줄을 보존한다. AI가 일정을 바탕으로 상상한 이야기임을 밝힌다.
- imageSource가 GENERATED이면 imageUrl은 API 원점 기준 경로다. 세션 쿠키를 포함해 조회한다. DEFAULT의 상대 경로는 API 원점의 공개 공통 삽화다. 인증 없이 요청하고 브라우저 캐시를 그대로 쓴다. 기존 HTTPS 주소도 지원한다. 외부 URL에 인증 정보를 붙이지 않는다. alt가 비면 장식 이미지로 처리한다. 로드 실패 시 본문과 페이지 이동을 유지한다.
- 현재 장과 다음 장만 읽는다. 첫 장에는 이전 장을 숨기고 마지막 장은 내 여행으로 돌아간다. 장 이동 시 새 제목으로 초점을 옮긴다. 기본 그림으로 대체되어도 글이 완성되면 월 1회분을 사용한다.

### FE 로컬 확인과 서버 연동

[일기 상태별 예제](diary-example.json)는 실제 Gemini 본문과 테스트용 ID 및 이미지 경로를 조합했다. UUID와 이미지 응답은 로컬 목 서버에서 대체한다. 원격 서버에 이 ID를 보내지 않는다.

1. 개인 저장본의 exportId를 사용해 POST /api/v1/me/trip-plan-exports/{exportId}/diaries에 opId(UUID)와 version(정수)을 전송한다. 202의 data.jobId를 보관한다. 통신 결과가 불명확하면 같은 본문으로 재시도한다.
2. GET /api/v1/me/diary-jobs/{jobId}에서 QUEUED와 RUNNING일 때만 2~5초 후 다시 조회한다. 화면을 벗어나면 멈추고 복귀 시 같은 ID로 재개한다. 남은 횟수는 data.remaining을 표시한다.
3. FAILED와 EXPIRED는 종료 상태다. 생성 횟수는 반환된다. 자동 재생성하지 않는다. 직접 입력 장소만 있는 여행에는 카탈로그 장소가 필요하다. 429는 월 한도, 503은 기능 미설정 가능성을 안내한다.
4. 로컬 Swagger는 문서 전용이다. 실제 연동은 스테이징 배포 후 카카오 세션과 CSRF로 확인한다.

## 연결 생존 확인과 복구

서버는 25초마다 웹소켓 프로토콜의 Ping 제어 프레임을 보낸다. 브라우저에서는 자동으로 Pong을 보내므로 별도 JSON PING을 만들지 않는다. 마지막 Pong 이후 60초를 초과한 첫 검사에서 서버가 1001 HEARTBEAT_TIMEOUT으로 닫을 수 있다. 정상적인 화면 이탈인지 먼저 확인한다. 편집 화면이 살아 있다면 멤버십과 로그인 세션을 확인한 뒤 지연을 늘려 재연결한다. 재연결 후 PLAN_READY와 readPlan, 누락된 변경 조회 순서를 다시 따른다. 애플리케이션 메시지 PLAN_HEAD는 누락 확인용이며 제어 프레임과 독립이다.
