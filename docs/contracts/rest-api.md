# Public REST API contract

2026-09-12 구현 전 계약. `/api/v1`, HTTPS JSON, `schemaVersion: "1.2"`를 현재 지도/후기 계약으로 고정한다. 여정 run/SSE 계약은 진행 단계 추가로 `1.3` 초안이며, 한옥 수결첩 계약은 `1.3`이다. 여정은 REST command와 SSE 알림을 함께 사용한다. 아직 배포된 API가 아니며, 계약·scaffold Issue는 먼저 발행할 수 있지만 각 기능 구현은 해당 OpenAPI와 FE fixture가 동결된 뒤 시작한다.

## 공통 계약

POST/PUT body 최대 16KiB, query trim+NFC 후 1..1000 code points. 인증/소유권은 [identity](../spring/identity-and-journey.md)를 따른다. 개인 응답은 `Cache-Control: no-store`. 모든 command POST는 `Idempotency-Key`(UUID), unsafe method는 CSRF header 필수다. OAuth redirect는 별도 state flow다. method/path/resource까지 operation scope로 hash한다. 같은 key/payload retry는 최초 응답을 반환하고 hash가 다르면 409. 인증·소유권 재검증 후에만 저장된 응답을 반환한다.

오류 형식은 `{schemaVersion:"1.2",code,message,requestId,details:{...}}`; message는 진단용 plain text이며 FE는 code로 문구를 결정한다. 400 VALIDATION_ERROR/CURSOR_INVALID, 401 AUTH_REQUIRED, 403 CSRF_INVALID, 404 NOT_FOUND, 409 VERSION_CONFLICT/ACTIVE_RUN/PINNED_REF/IDEMPOTENCY_CONFLICT/PROPOSAL_EXPIRED/SAVE_LIMIT, 410 CURSOR_EXPIRED, 413 PAYLOAD_TOO_LARGE, 422 JOURNEY_SCOPE_UNSUPPORTED/PRIVACY_REDACT_REQUIRED/SAFETY_BLOCKED, 429 RATE_LIMITED, 503 SERVICE_UNAVAILABLE를 구분한다. 일일 AI quota가 없거나 provider가 실패해도 후보가 있으면 `AI_QUOTA_EXCEEDED`는 내부 degraded reason으로만 기록하고 같은 run을 BASELINE으로 완료한다. 422 입력 거절은 exploration run이나 원문 turn을 만들지 않는다. 429는 초 단위 Retry-After, details.retryAfterMs를 함께 준다. 알려진 비동기 run 실패는 SSE terminal event와 GET snapshot 모두에서 같은 error code를 보이며, SSE 연결 자체 실패는 GET 실패와 구분한다. 여정 AI의 intake와 provider 경계는 [AI guardrail·adapter harness](../ai/journey-guardrails.md)를 따른다.

Journey AI 생성·대화 턴 요청의 HTTP 429는 위 공통 오류 필드를 유지하고 `classification: "RATE_LIMITED"`, `status: 429`를 추가한다. 이 두 필드는 `/api/v1/explorations`, `/api/v1/explorations/{explorationId}/turns`와 호환 생성 경로 `/api/journey-curator/explore`의 제한 응답에만 적용한다. 로그인 admission·수결 랭킹 등 다른 API의 429에는 적용하지 않는다. 응답 예시는 [FE 전달서](frontend-handoff.md#journey-ai-429-응답-호환-필드-520), 기계 판독 제약은 [Journey OpenAPI](openapi/journey.openapi.yaml)를 따른다.

## 한옥 수결첩: 로그인 회원의 위치 체크인

수결 정의는 `GET /stamps`에서 공개 조회하고, 개인 획득 상태는 로그인 후 `GET /me/stamp-book`에서만 조회한다. `POST /places/{placeId}/check-ins`는 세션, CSRF, UUID `Idempotency-Key`, 브라우저 위치가 모두 필요하다. 새 체크인은 201, 같은 회원·장소·UTC 15분 구간의 반복 체크인은 200이며 기존 row를 반환한다.

서버는 active Catalog의 한옥 계열 장소에 대해서만 PostGIS 거리를 계산한다. 위치 정확도는 100m 이하여야 하며 성공 조건은 `distanceMeters - accuracyMeters <= 200`이다. 요청한 위도·경도 원문은 DB나 응답에 남기지 않는다. 개인 응답은 `no-store`이고, KST 하루 성공 체크인은 회원당 30회로 제한한다. 422는 `LOCATION_ACCURACY_TOO_LOW` 또는 `OUTSIDE_CHECK_IN_RADIUS`, 429는 `CHECK_IN_RATE_LIMITED`, 의존 서비스 장애는 503 `SERVICE_UNAVAILABLE`다. 기계 판독 계약과 상세 DTO는 [한옥 수결첩 OpenAPI](openapi/hanok-stamps.openapi.yaml)를 기준으로 한다.

### 수결 공개 랭킹과 참여 설정 (`1.3`)

`GET /stamps/leaderboard?limit=20`은 비로그인도 조회할 수 있다. `limit`은 기본 20, 허용 범위 1~100이다. 목록에는 명시적으로 참여한 활성 회원만 서버 생성 익명 별명과 공개 UUID로 나타난다. 동의하지 않은 회원, 철회한 회원, 비활성 회원은 점수가 있어도 목록에 없다. `GET /me/stamp-ranking`은 로그인 회원의 참여 여부, 본인 진행률, 참여 중인 경우의 순위와 별명, 전체 참여자 수를 반환한다. 미참여도 200이며 `publicNickname`, `nicknameType`, `rank`가 `null`이다.

`PUT /me/stamp-ranking`은 세션 cookie, `/auth/csrf`에서 받은 token과 CSRF cookie, `X-CSRF-TOKEN` header, JSON `{"participating":true}` 또는 `{"participating":false}`를 요구한다. 성공하면 개인 조회와 같은 `1.3` snapshot을 200으로 반환한다. 같은 상태의 재요청은 멱등적이다. 참여 시작·재참여는 마지막 실제 변경 후 5초 제한이 있으며, 너무 이르면 429 `RATE_LIMITED`와 초 단위 `Retry-After`, `details.retryAfterSeconds`를 준다. 철회에는 이 제한이 없다. 요청 형식과 `limit` 오류는 400 `VALIDATION_ERROR`, 세션 없음은 401 `AUTH_REQUIRED`, CSRF 오류는 403 `CSRF_INVALID`, 일시 장애는 503 `SERVICE_UNAVAILABLE`이다.

순위는 활성 수결 획득 수 내림차순 → 서로 다른 활성 지역 수결 권역 수 내림차순 → 마지막 활성 수결 획득 시각 오름차순(`null` 마지막) → 공개 UUID 오름차순으로 결정하는 중복 없는 ordinal 순위다. 전체 참여자에게 순위를 매긴 뒤 `limit`을 적용한다. 세 응답은 모두 `Cache-Control: no-store`이며, 철회가 commit된 뒤 시작한 새 공개 조회에서 해당 프로필이 빠진다. 회원 ID, OAuth 정보, 위치·장소·체크인 기록과 마지막 수결 시각은 공개 응답에 없다. FE 호출 예제와 화면 상태는 [한옥 수결첩 API 인계서](../toFE/hanok-stamp-book-api-handoff-2026-09-26.md#익명-공개-랭킹-연동)를 따른다.

## 지도와 후기: 1.2 단일 계약

지도 게시글은 `VisitReview` 장소 방문 짧은 후기다. FE의 `visited`, “지도 게시글”, “온기 후기”는 모두 같은 VisitReview 모델을 뜻하며 별도 리소스가 아니다. 현재 지도에서는 행정구역 집계를 탐색하고, 사용자가 지역을 명시적으로 선택한 뒤에만 후기 본문을 읽는다. 지도 drag/zoom, 반경, viewport는 서버 본문 조회를 만들지 않는다.

| GET | 요청 | 응답 |
|---|---|---|
| `/visit-review-regions` | `parentRegionCode?` | 시·도 또는 선택 부모의 시·군·구 집계, `regionRevision`, `countsAsOf`, `unassignedCount` |
| `/regions/resolve` | `lat,lng` | 위치 동의 후의 후보 행정구역. 응답은 `no-store` |
| `/visit-reviews` | `scope=ALL|REGION`, `regionCode`는 REGION에서만 필수, `limit`, `cursor?` | `schemaVersion:"1.2"`, 필터 기준 `totalCount`를 포함하는 ReviewPage |
| `/places/{id}/visit-reviews` | `limit`, `cursor?` | 장소 필터가 고정되고 `totalCount`를 포함하는 동일 ReviewPage |

`NEARBY`, `VIEWPORT`, `radiusMeters`, bbox 파라미터는 1.2에서 지원하지 않으며 전달되면 400이다. ALL은 전체 공개 후기 최신순, REGION은 하나의 canonical 행정구역 최신순이다. 목록 정렬은 `createdAt DESC,id DESC`, limit은 1..50이다. cursor는 version/filterHash/limit/lastCreatedAt/lastId/asOf/regionRevision/expiresAt을 scope에 묶고 10분 뒤 만료한다. 새 filter/region/limit은 첫 페이지부터 시작한다.

FE는 집계 선택 전 기존 결과를 유지하고, `이 지역 후기 보기` 성공 후에만 목록·핀을 교체한다. 지도 이동은 UI 표현이며 데이터 요청이 아니다. 후기 작성·삭제 뒤에는 현재 지역 첫 페이지와 부모 집계만 무효화한다. 지도에는 SSE와 주기 polling을 사용하지 않는다.

## 지도 작성과 소유권

| Method/path | 요청 | 응답 / 조건 |
|---|---|---|
| POST /places/{placeId}/visit-reviews | `{text,mood?,score?,tags?}` | 201 VisitReview + Location; 회원/공개 장소; text는 NFC/trim 후 1..300 code points, CRLF→LF, 개행 최대4개; mood는 북적/한적, score는 1..5, tags는 최대 5개·각 20 code points; 사진/댓글 없음 |
| DELETE /visit-reviews/{id} | body 없음 | 204, 작성자만; 동일 본인 삭제 재호출 204, 타인 404 |
| POST /visit-reviews/{id}/reports | `{reason,detail?}` | 202; 회원, 본인 후기는 403, 같은 회원의 열린 신고는 200 기존 상태 |
| GET /places/{id} | canonical id | 200 기존 CanonicalPlace; 삭제/비공개 404 |

후기는 기본 `PUBLISHED`로 게시한다. 신고와 고신뢰 PII/위협 탐지로 `HIDDEN`이 될 수 있으며, 운영자 판정만 `PUBLISHED`, `HIDDEN`, `REMOVED`를 전환한다. 신고 수만으로 자동 숨김하지 않는다. 모든 판정은 actor, reason, 이전/이후 상태, 시각을 audit record로 남기며 일반 회원에게 moderation detail을 공개하지 않는다. HTML 실행·URL fetch는 하지 않는다. 금칙어는 보조 신호이며 SQL parameterization/출력 escaping/객체 인가를 대신하지 않는다.

## 여정 endpoint와 불변식

| Method/path | 요청 필드 | 성공 |
|---|---|---|
| GET /explorations | limit 1..50 default20, cursor? | 200 대화 목록 `ExplorationPage`; member는 본인 및 유효 grant, guest는 본인 exploration만 |
| POST /explorations | query, locale="ko-KR", regionCode? | 202 RunAccepted |
| GET /explorations/{id} | 없음 | 200 ExplorationSnapshot |
| DELETE /explorations/{id} | Idempotency-Key, CSRF | 204 즉시 숨김·active run 취소·삭제 queue 등록 |
| GET /explorations/{id}/turns | limit 1..50 default20, cursor? | 200 sanitized transcript `ExplorationTurnPage`, 최신 turn부터 cursor paging |
| POST /explorations/{id}/turns | clientTurnId UUID, baseVersion int>=0, query, clarificationAnswer? | 202 RunAccepted |
| GET /explorations/{id}/runs/{runId} | 없음 | 200 RunSnapshot, 소유권과 run 소속 확인 |
| GET /explorations/{id}/runs/{runId}/events | `Accept: text/event-stream`, `Last-Event-ID?` | SSE progress/terminal notification; 소유권과 run 소속 확인 |
| POST /explorations/{id}/runs/{runId}/cancel | `{}` | 200 RunSnapshot; terminal이면 기존 terminal 응답 |
| POST /explorations/{id}/actions | commandId UUID, baseVersion, action | 200 ExplorationSnapshot |
| POST /saved-journeys | explorationId, baseVersion, title(1..80) | 201 SavedJourney; 동일 source version 기존 저장은 200 |
| GET /saved-journeys | limit 1..50 default20,cursor? | 200 `{items:[SavedJourneySummary],totalCount,nextCursor,hasMore}`; savedAt DESC,id DESC |
| GET /saved-journeys/{id} | 없음 | 200 SavedJourney; 읽기 전용 |
| POST /saved-journeys/{id}/resume | `{}` | 201 `{exploration:ExplorationSnapshot,unavailableRefs:PlaceRef[]}` |
| DELETE /saved-journeys/{id} | 없음 | 204 본인만 |
| PUT /saved-resources/places/{placeId} | body 없음 | 200 `{resourceType:"PLACE",resourceId,savedByMe:true,savedAt}`; 회원+공개 장소 |
| DELETE /saved-resources/places/{placeId} | body 없음 | 204; 회원, 없어도 성공 |
| PUT /saved-resources/odii-stories/{storyId} | body 없음 | 200 `{resourceType:"ODII_STORY",resourceId,savedByMe:true,savedAt}`; 회원+공개 오디 |
| DELETE /saved-resources/odii-stories/{storyId} | body 없음 | 204; 회원, 없어도 성공 |
| GET /saved-resources | type=PLACE 또는 ODII_STORY, limit 1..50 default20,cursor? | 200 `{items:[SavedResourceSummary],totalCount,nextCursor,hasMore}`; savedAt DESC,id DESC |
| GET /me/timeline | month=YYYY-MM, limit 1..50 default20,cursor? | 200 `{month,groups,totalCount,nextCursor,hasMore,unavailableCount}`; occurredAt DESC,id DESC |
| GET /members/me | 없음 | 200 `{id,displayName,characterId,backgroundId}`; 401 비회원 |
| PATCH /members/me | `X-CSRF-TOKEN`, 변경할 프로필 필드 1개 이상 | 200 전체 현재 프로필; 400 검증 오류; 401 비회원; 403 CSRF 오류 |
| GET /auth/csrf | 없음 | 200 `{token,headerName:"X-CSRF-TOKEN"}` + guest cookie 필요 시 |
| GET /auth/kakao/login | returnTo=/discover, explorationId? | 302 Kakao; 소유권 확인 후 state 발급 |
| GET /auth/kakao/callback | code,state 또는 OAuth error | 303 /discover?auth=success\|failed; 실패 시 기존 guest board 유지 |
| POST /auth/logout | `{}` | 204 현재 세션 폐기, guest snapshot 삭제 안 함 |
| DELETE /members/me | 없음 | 202 `{status:"DELETING"}`; token 즉시 폐기 |

Saved 목록 cursor는 member ID/limit/lastSavedAt/lastId/asOf/10분 만료를 묶는다. saved에는 pending proposal·원문 turn·guest token·사용자 위치를 넣지 않는다. 로그인 성공 자체로 자동 저장하지 않고 FE가 유지한 저장 intent로 POST한다.

SavedResource 목록 cursor도 member ID/type/limit/lastSavedAt/lastId/asOf/10분 만료를 묶는다. `type` 생략으로 장소와 오디를 섞어 반환하지 않는다. `PLACE` item은 현재 공개 place projection으로 `placeId,name,category,regionName,thumbnailUrl|null,savedByMe:true`를 hydrate한다. `ODII_STORY` item은 현재 공개 오디 projection으로 `storyId,spotId,title,placeId|null,durationSeconds|null,savedByMe:true`를 hydrate한다. 비회원은 저장 상태를 서버에 쓰지 않으며 FE가 임시 intent를 보존한 뒤 로그인 후 같은 PUT을 다시 보낸다. 장소 카드와 오디 카드 public DTO는 로그인 회원일 때 `savedByMe:boolean`을 포함한다. 익명 응답은 `savedByMe:false`로 내려도 되지만, localStorage 값을 서버 truth처럼 신뢰하지 않는다.

### `PLACE`는 한옥 화면과 지도가 공유하는 관광 장소 찜이다

`PLACE`는 한옥 화면만의 별도 북마크도, 관광공사 원본의 `contentId`를 저장하는 기능도 아니다. Spring catalog가 공개한 **canonical `placeId` 하나**를 회원이 저장하는 공통 기능이다. 따라서 한옥·한옥 숙박·한옥 카페·한옥 체험·전통시장과, 지도에 공개되는 일반 관광지가 같은 PUT/DELETE endpoint와 같은 `savedByMe` 상태를 사용한다. 최초 허용 category와 공급자 분류의 실제 매핑은 provider fixture에서 검증하며, 공개되지 않았거나 매핑이 불명확한 source row는 저장 대상이 아니다.

한옥 목록/상세와 지도 장소 카드의 로그인 회원 응답에는 `savedByMe`를 포함한다. 비회원은 `false`를 받을 수 있으나, 하트 클릭은 서버 저장이 아니라 로그인 후 재실행할 intent일 뿐이다. Spring은 `PUT /saved-resources/places/{placeId}`에서 현재 공개 상태를 다시 검증하고, 같은 회원·장소의 반복 PUT은 같은 saved state를 반환한다. 이미 해제된 장소의 반복 DELETE도 성공한다.

Odii는 장소를 발견하게 하는 콘텐츠다. `audio_place_odii_links`의 검수된 연결이 있는 Odii spot/story 화면은 연결된 canonical 장소 카드를 보여 주고, 그 카드도 `PLACE`로 저장한다. 이야기를 나중에 다시 재생하려는 사용자를 위한 `ODII_STORY` 저장은 보조 기능으로 유지하되, Odii 화면의 기본 찜 경험은 연결된 관광 장소를 저장하는 것이다. 원본 Odii ID나 KTO 원본 ID를 browser가 저장·비교하는 API는 제공하지 않는다.

`GET /me/timeline`은 내 정보 화면의 월간 흐름 API다. `month`는 KST 기준 `YYYY-MM`이며 생략하면 현재 월이다. item type은 `SAVED_PLACE`, `SAVED_ODII_STORY`, `SAVED_JOURNEY`, 후속 `WROTE_VISIT_REVIEW`다. 서버는 day별 group을 내려주고, 각 item은 `id,type,occurredAt,title,subtitle,thumbnailUrl,target`을 가진다. `SAVED_PLACE`의 `title`은 현재 공개 장소명, `subtitle`은 사람이 읽을 수 있는 장소 category·지역, `occurredAt`은 사용자가 찜한 시각이다. FE는 이를 예컨대 “9월 13일에 전주 한옥마을을 찜했어요”처럼 렌더한다. `target`은 `{type:'PLACE',placeId}` 또는 `{type:'ODII_STORY',storyId,placeId|null}` 또는 `{type:'SAVED_JOURNEY',savedJourneyId}`다. 월간 타임라인은 개인 응답이므로 no-store이며, 다른 회원에게 공유하지 않는다. cursor는 member/month/limit/lastOccurredAt/lastId/asOf/10분 만료를 묶는다.

## 빠진 public DTO와 상태 전이를 보완한다

기존 seven-day handoff의 Candidate/Board/JourneyLeg/RelationView 형식은 유지하며 아래 타입을 우선 적용한다. 모든 응답의 schemaVersion은 1.1이다.

```ts
type ResourceRef = { type: 'PLACE'|'REGION'|'TOPIC'; id: string };
type PlaceRef = {type:'PLACE';id:string};
type Action =
  | {type:'PIN'|'UNPIN'|'EXCLUDE'|'UNEXCLUDE';resourceRef:PlaceRef}
  | {type:'APPLY_PROPOSAL'|'DISMISS_PROPOSAL';proposalId:string};
type Clarification = {
  id:string; reason:'REGION_MISSING'|'REGION_AMBIGUOUS'|'UNSUPPORTED_CONDITION'|'AMBIGUOUS_TARGET'|'CONFLICTING_CONDITIONS'|'UNSUPPORTED_SCOPE'|'SEMANTIC_LOSS';
  question:string; choices:{id:string;label:string;regionCode:string|null}[];
  allowFreeText:boolean;
};
type ClarificationAnswer = {clarificationId:string;choiceId:string|null;text:string|null};
type RunAccepted = {schemaVersion:'1.3';explorationId:string;runId:string;
  stateVersion:number;runUrl:string;eventsUrl:string;snapshotUrl:string};
type RunSnapshot = {
  schemaVersion:'1.3';runId:string;status:'QUEUED'|'RUNNING'|'COMPLETED'|'FAILED'|'CANCELLED';
  engine:'LLM'|'BASELINE'; degradedReason:'AI_QUOTA_EXCEEDED'|'AI_TIMEOUT'|'AI_INVALID_RESPONSE'|'AI_SERVICE_UNAVAILABLE'|null;
  stage:'INTERPRETING'|'RETRIEVING'|'SELECTING_EVIDENCE'|'GENERATING'|'VALIDATING'|'PERSISTING'|null;
  sequence:number; // last Spring-owned public SSE sequence; QUEUED starts at 0
  outcome:'INITIAL_BOARD'|'PROPOSAL'|'CLARIFICATION_REQUIRED'|'NO_RESULTS'|null;
  clarification:Clarification|null;retryAfterMs:number;createdAt:string;
  startedAt:string|null;deadlineAt:string;error:{code:string;requestId:string}|null;
};
```

확인 질문은 1..200 code points, choices 0..5개다. allowFreeText=true일 때 자유 답변을 허용한다. answer의 choiceId/text는 정확히 하나만 non-null이고 choiceId는 제공한 선택지여야 한다. 같은 exploration의 최신 완료 확인 질문에만 답할 수 있다. 오래된 ID는409 VERSION_CONFLICT다. 지역 미확정이면 검색 없이 COMPLETED+CLARIFICATION_REQUIRED를 반환한다. 후속 turn은 board=null이어도 새 run을 만든다.

- COMPLETED만 outcome이 필수다. FAILED/CANCELLED는 outcome/clarification=null. QUEUED는 startedAt/stage=null. 모든 terminal은 retryAfterMs=0, FAILED만 error가 필수다. `degradedReason`은 `engine=BASELINE`이고 LLM을 요청했으나 quota/provider 결과를 쓰지 못했을 때만 non-null이며, FE는 이를 raw 장애 문구가 아닌 기본 탐색 결과 표시로 쓴다.
- Snapshot은 기존 board/pinnedRefs/pendingProposal/recentHistory에 excludedRefs:PlaceRef[], latestRun:RunSnapshot|null, execution:{dataMode,engine,rankingVersion,datasetRevision}를 추가한다. 최초 board/pendingProposal/latestRun은 null이며 성공한 공개 보드/제안 후보는 1~5개다. pinnedRefs는 별도로 최대 3개를 유지한다.
- Proposal의 orderedRefs:PlaceRef[]는 최종 board의 완전한 순서다. 중복이 없고 kept+added의 집합과 같다. Spring은 해당 순서로 leg를 재계산하며 AI가 이동시간을 생성하지 않는다.
- PIN/UNPIN/EXCLUDE/UNEXCLUDE/APPLY는 실제 상태가 바뀌면 stateVersion+1, no-op은 version 불변이다. EXCLUDE는 pin 상태면409 PINNED_REF이며 UNPIN이 먼저 필요하다. EXCLUDE는 board에서 제거·excluded 추가·leg 재계산을 원자적으로 수행한다. 모두 제외되면 board=null이지만 version은 계속 증가한다. UNEXCLUDE는 검색 허용만 복구하며 board에 자동 추가하지 않는다. excluded는 exploration 수명 동안 최대100개다.
- command는 baseVersion을 반드시 검사한다. active run 중 action/save는409 ACTIVE_RUN이며 먼저cancel할 수 있다. pending proposal 중 pin/exclude 변경은 proposal을 INVALIDATED로 만든다. DISMISS는 version을 바꾸지 않고 pending만 제거한다. APPLY는 version/expiry/pin/exclude/공개 상태를 재검증하고 단일 transaction으로 교체한다.
- board=null에서 후보 생성 성공은 현재 version+1로 확정한다(최초0→1). board가 있는 turn은 proposal을 만들고 version을 유지한다. NO_RESULTS/CLARIFICATION/FAILED/CANCELLED는 기존 board/version을 보존한다. pending 중 새 turn이 승인되면 기존 proposal을 INVALIDATED로 만든다.

## SSE 진행 알림과 snapshot 복구

> 1단계 작업 항목 프레임(`run.item.started`, `run.item.completed`, schemaVersion `1.4`)은 `onmaru.journey.run-items.enabled=true`일 때만 발행한다. 기본값은 `false`다. 클라이언트가 이 프레임을 렌더링할 준비가 된 뒤에만 켠다.
> - `run.item.started`: `{schemaVersion, runId, sequence, itemId, stepKey}`. stepKey는 `UNDERSTAND | SEARCH | SELECT | WRITE | CHECK`.
> - `run.item.completed`: `{schemaVersion, runId, sequence, itemId, status(DONE|SKIPPED), detail}`. 1단계의 `detail`은 항상 빈 객체다. 개수는 AI 엔진 콜백 확장 후 추가한다.
> - `itemId`는 `{stepKey}-{startSequence}` 형식이며 같은 run 안에서 유일하다.
> - 항목 상태는 인스턴스 메모리에만 있다. 스냅샷에는 `steps[]`가 없고, 재연결은 같은 인스턴스의 replay로만 복구한다. 복구가 불가능하면 기존처럼 스냅샷 `GET /runs/{runId}`를 읽는다.


SSE는 여정 run의 UX 채널이며 상태의 정답은 PostgreSQL run/snapshot이다. 현재 여정 run/SSE schemaVersion은 1.3 초안이다. RunAccepted, RunSnapshot, 이를 포함하는 ExplorationSnapshot만 여정 run 계약 버전을 1.3으로 올리며, 무관한 여정 저장·목록 schema는 별도 개정 전까지 기존 버전을 유지한다. `events` endpoint는 `Cache-Control: no-store`, `Content-Type: text/event-stream`, 15초 heartbeat를 사용하고 다음 이벤트만 전송한다.

| event | data | 의미 |
|---|---|---|
| `run.stage` | `schemaVersion,runId,status,stage,sequence` | QUEUED/RUNNING 및 해석·검색·근거 선택·생성·검증·저장 진행 |
| `run.text.delta` | `schemaVersion,runId,sequence,text` | 기존 schema에 보존된 임시 narration envelope. 첫 출시에서는 발행하지 않음 |
| `run.terminal` | `runId,status,outcome,errorCode?,sequence` | COMPLETED/FAILED/CANCELLED 알림. 결과 본문은 포함하지 않음 |
| `heartbeat` | `runId,sequence` | 연결 유지. 업무 상태 변경이 아님 |
| `reset` | `runId` | replay buffer에 없는 `Last-Event-ID` 또는 서버 재시작. 즉시 GET 재동기화 |

`RunSnapshot`과 `RunAccepted` schemaVersion은 1.3이며, `ExplorationSnapshot`도 nested latestRun과 함께 1.3이다. 기존 1.2 SSE schema/fixture는 호환용으로 보존한다. 호환 client 배포 전에는 새 stage를 발행하지 않는다. `RunSnapshot.sequence`는 현재 snapshot과 원자적으로 commit된 마지막 public event sequence이며, QUEUED는 0이다.

새 public stage·text delta·terminal 이벤트가 저장될 때 Spring이 run별 sequence를 1씩 증가시킨다. SSE `id`는 `data.sequence`와 항상 같으며, FastAPI 내부 ordinal은 이 sequence에 영향을 주지 않는다. heartbeat는 현재 sequence만 되풀이하며 증가시키지 않고, `reset`은 id/sequence가 없다. stage가 실제로 바뀌지 않은 재전송은 새 `run.stage`나 새 sequence를 만들지 않는다. 새 연결의 현재 stage bootstrap은 snapshot의 기존 sequence를 사용한다.

같은 EventSource의 재연결에서는 브라우저가 보낸 `Last-Event-ID` 이후의 연속 이벤트를 replay buffer에서 오름차순 재생한다. cursor가 buffer 밖이거나 현재 sequence보다 앞서 있거나, 서버 재시작 등으로 연속 replay가 불가능하면 Spring은 `reset`을 보내고 stream을 이어 붙이지 않는다. FE는 EventSource를 닫고 GET run 및 exploration snapshot으로 복구한다. snapshot이 QUEUED/RUNNING이면 새 EventSource를 열어 stale cursor 없이 재구독하고, terminal이면 다시 구독하지 않는다. 새 연결의 현재 stage bootstrap은 snapshot sequence를 그대로 사용한다. FE reducer는 GET snapshot과 이미 처리한 sequence보다 같거나 작은 프레임을 중복 적용하지 않는다. 탭 복귀도 GET snapshot을 먼저 읽는다. terminal event는 알림만 제공하며, 수신 즉시 stream을 닫고 GET run과 exploration snapshot으로 최종 결과를 결정한다.

`run.text.delta` schema는 이전/미래 호환을 위해 보존하지만 **첫 출시에서는 서버가 발행하지 않는다**. 첫 출시 FE는 `run.stage` 진행 이벤트와 GET snapshot의 구조화 결과만 렌더한다. narration 도입은 별도 versioned contract decision이 필요하다.

SSE 연결 종료는 cancel이 아니며, cancel은 명시 command만 상태를 바꾼다. 20초 deadline과 sweeper는 SSE 연결 유무와 무관하다. EventSource가 쓸 수 없는 환경에서는 1초 간격 GET polling을 **호환성 fallback**으로만 사용한다. POST 응답 유실은 같은 `Idempotency-Key`로 재송신한다.

## FE traceability와 검증 fixture

| 원래 계약/기능 | 개선 계약 | 검증 fixture |
|---|---|---|
| BE-REQ-004 / MAP-F001 | 기존 places/nearby 유지, 방문 후기 별도 | 장소 목록과 후기 목록을 구분 |
| MAP-F003 관련 새 VR-01 | region 집계/명시적 목록/cursor | 지도 이동은 본문 요청0, 지역 확정 뒤 목록 교체 |
| 새 VR-02/03, 기존 온기와 별도 | 회원 작성/본인 삭제/좋아요 | mine 위조, 타인삭제404, 중복좋아요1개 |
| BE-REQ-010 관광 장소 찜 | canonical `placeId` PUT/DELETE, `savedByMe`, 월간 `SAVED_PLACE` | 한옥·지도·Odii 연결 카드가 같은 ID를 저장하고 로그인 intent·비공개 처리를 검증 |
| JX 질문/제외 | clarification, EXCLUDE | 지역미지정→질문→첫board; pin제외409 |
| JX 저장/재개 | saved resume | 새기기login→saved→resume→turn |
| JX 제안/순서/SSE | version/pin/orderedRefs/events | A,C유지+B추가→A,B,C; replay 공백→GET 재동기화 |

기계 판독 계약은 [방문 후기 OpenAPI](openapi/visit-reviews.openapi.json), [여정 OpenAPI](openapi/journey.openapi.yaml), [SSE parsed-frame JSON Schema 1.3](schemas/journey-sse-event.schema.json), [SSE schema 1.2](schemas/journey-sse-event.v1.2.schema.json), [reconnect/reset fixture 목록 1.3](fixtures/journey-sse-fixtures.json), [SSE fixtures 1.2](fixtures/journey-sse-fixtures.v1.2.json)을 함께 제공한다. 구현 전에는 이 fixture를 FE reducer와 Spring serializer contract test로 실행한다. prose 검토를 runtime contract test 통과로 간주하지 않는다.

## 장소 방문 후기와 좋아요 상세 정책

확정된 사용자 요구는 한옥·한옥 숙박·한옥 카페·한옥 체험·전통시장 방문 후 짧은 후기, 좋아요, 대댓글 없음이다. 길이300자/5줄, 댓글 전체 제외는 구현 시작값 제안이다. 작성 대상은 catalog의 검수된 visitReviewEligible=true 장소이며 위 다섯 종류를 초기 allowlist로 둔다. 방문 인증/GPS 체크인은 요구하지 않으므로 ‘인증 방문’ 배지를 만들지 않는다. 후기 작성자의 실명·provider profile은 노출하지 않고 mine만 표시한다.

| Method/path | 인증/요청 | 응답 |
|---|---|---|
| GET /places/{id}/visit-reviews | 공개,limit/cursor | 동일 ReviewPage, place filter |
| PUT /visit-reviews/{id}/likes/me | 회원+CSRF, body 없음 | 200 `{likedByMe:true,likeCount:integer>=0}` |
| DELETE /visit-reviews/{id}/likes/me | 회원+CSRF | 200 `{likedByMe:false,likeCount:integer>=0}` |

PUT/DELETE는 원하는 상태 설정이므로 toggle endpoint를 사용하지 않는다. key 없이도 DB PK(review_id,member_id)로 멱등이다. 본인 후기 좋아요는403 SELF_LIKE_FORBIDDEN. 숨김/삭제 후기는404. 회원 ACTIVE→후기 row 순서로 잠금 후 INSERT ON CONFLICT DO NOTHING 또는 DELETE, count 조회를 한 transaction에서 수행한다. 좋아요 수는 별도 mutable counter 없이 해당 review PK prefix COUNT로 계산, 응답은 그 transaction의 관측값이다. 삭제는 같은 후기 잠금으로 경합을 직렬화하고 목록에서 즉시 제외한다. 페이지 좋아요 수는 최대50개 review ID만 한 grouped query로 조회하여 N+1을 피한다.

FE는 후기별 좋아요 변경 요청을 직렬화하고 마지막 사용자 의도에 맞는 PUT/DELETE를 보낸다. optimistic UI는 실패 시 이전 값으로 복원하고401이면 로그인 안내한다. 다른 사용자의 좋아요는 다음 GET/refresh 때 반영되며 실시간 동기화를 약속하지 않는다. 좋아요는 v1 지도 최신순이나 여정 ranking에 가중하지 않는다. 추후 인기순은 조작 방지·시간창·cursor 정렬 계약을 별도로 검토한다. 동일 회원이 장소에 여러 후기를 작성하는 것은 허용하지만 작성 rate limit을 적용한다.

## 공간 SQL의 소유권과 실행 기준

Catalog의 `place_identity`에 연결된 현재 published `place_versions`에서 공간 eligibility를 읽는다. Community repository가 catalog table을 직접 수정하지 않으며 Catalog의 공개 read view/port를 사용한다. 장소 좌표가 없는 글은 지도 범위에 포함할 수 없으므로 방문 후기 작성 eligibility는 유효 좌표를 요구한다.

REGION 목록은 published place의 canonical `region_id`와 공개 후기의 `created_at DESC,id DESC` keyset을 함께 적용한다. 위치 동의는 `/regions/resolve`의 경계 조회에만 사용하며, 후기 본문 SQL에 반경·bbox predicate를 넣지 않는다. 전국 ALL과 밀집/희소 REGION의 실행 계획을 10만건 fixture에서 비교한다. 부모 집계는 공개 leaf region GROUP BY로 계산하며, 필요할 때만 별도 projection을 검토한다. SQL timeout2초를 넘으면503, FE는 기존 결과+재시도 안내를 유지한다. 지도목록 목표p95 500ms는 측정할 목표이며 현재실측값이 아니다.

## DataLab 운영 수집 명령

`POST /api/v1/operations/datalab/visitor-sync`는 production profile에서만 노출되는 staging 운영 명령이다. 요청 body와 provider URL override는 받지 않으며 `Authorization: Bearer <token>`으로 `datalab.operations-token` secret을 검증한다. 현재 token과 rotation overlap 중인 이전 token만 허용한다.

성공 응답은 배포 동일성 검증용 `buildGitSha`와 `published`, `observationCount`, `skippedCount`, `quarantinedCount`, `reasons`만 반환한다. region code, DataLab source code, source URL, credential, 원본 응답은 포함하지 않는다. scheduler·운영 endpoint·replica 전체에서 이미 수집 중이면 PostgreSQL advisory lock으로 `409 Conflict`, 인증 실패는 `401 Unauthorized`다. skip 또는 quarantine 결과는 새 revision을 게시하지 않으며 이전 `kto-datalab-visitor` active revision을 유지한다.

되묻기 사유에는 AI의 `AMBIGUOUS_TARGET`, `CONFLICTING_CONDITIONS`, `UNSUPPORTED_SCOPE`, `SEMANTIC_LOSS`도 전달된다. FE는 갱신된 `journey.openapi.yaml`로 타입을 재생성하고 `response.clarification.question`을 표시한다.

## 턴 반응 수집 (#892)

`POST /api/v1/explorations/{explorationId}/turns/{turnId}/reactions`는 실제 소유자의 회원/게스트 인증과 기존 CSRF cookie/header 및 `Idempotency-Key`를 요구한다. `turnId`는 transcript의 clientTurnId다. body는 UUID `eventId`, enum `type`만 받으며 선택지 문구·자유입력 내용·칩 텍스트·회원 식별자는 받지 않는다. type은 `CLARIFICATION_CHOICE`, `CLARIFICATION_FREE_INPUT`, `CLARIFICATION_SKIP`, `CHIP_EDIT`, `CARD_CLICK`, `LIKE`, `DISLIKE`, `NO_RESPONSE_EXIT`다. 자유입력은 입력 발생 사실만 기록한다. 읽기용 guest-to-member grant가 이 쓰기 권한을 확대하지 않는다.

202/no-store `{schemaVersion:"1.3",eventId,accepted:true}`를 반환한다. 같은 멱등 키/본문은 같은 응답을 반환하며 키 재사용/다른 본문은 409다. 같은 턴의 eventId/type 재전송은 한 행만 저장하고 다른 type 재사용은 400이다. 타인/삭제/만료 대화 또는 없는 턴은 404, 인증 부재 401, CSRF 위반 403이다. 별도 actor당 60회/분 budget을 적용하며 초과 시 기존 429 RATE_LIMITED envelope와 Retry-After를 반환한다. 재전송은 budget을 추가 소모하지 않으며 journey.ai 사용량과 무관하다.

## 관리자 탐색 관측 (#893)

`/api/v1/admin/journey-diagnostics`의 실패함/daily/evaluation-candidate GET은 기존 관리자 access JWT의 ADMIN 역할만 허용한다. EDITOR403/일반 사용자401, 모든 응답 no-store. export는 safeQuery 경로의 maskedQuery/failureCode만 반환하고 원문/식별자/hash/AI payload는 제외한다. [OpenAPI](openapi/journey-diagnostic-ops.openapi.yaml)와 [분모·알림 운영 경계](../operations/runbooks/journey-diagnostic-operations.md)를 따른다. 라벨이 필요한 지표는 NOT_MEASURED이며 proxy는 별도 이름으로 반환한다.

## 근거 등급 metadata (#895)

TurnResponse와 JourneyBoard의 optional `grounding`은 기존 이유·응답 필드를 유지하는 additive 확장이다. places[placeId].claims의 tier/reportedSources 및 summaryClaims를 전달하고 tier가 없던 legacy는null로 보존한다. verificationScope=STRUCTURAL_ONLY는 AI가 보고한 근거의 참조/상한 검사 범위이며 의미·source 진위를 독립 확인했다는 뜻이 아니다. A<B<C의 참조별 상한과 A의FACT 제약은 검사하되 wire에 없는 support_type/사용자 조건을 추정하지 않는다.

`unverifiedConditionsStatus=NOT_REPORTED`와 `unverifiedConditions=[]`는 보고없음이며 모든 조건 충족/확인된 빈목록이 아니다. 현재REPORTED는 발행하지 않고 실제 목록 계약은 [AI#165](https://github.com/YRootLab/onmaru-ai-engine/issues/165)로 남긴다. #895는 부분 구현으로OPEN 유지 대상이다.

기존 transcript serializer의 placeReasons를 optional map으로 문서화했다. PROPOSAL TurnResponse는 기존 board=null/proposal-object와 기존 hydration의 board-object/proposal=null을 각각 명시variant로 허용한다. 둘다object/둘다null의 무조건 허용은 추가하지 않는다.

[BE#906](https://github.com/YRootLab/OnMaru-backend/issues/906)의 2026-12-03 사용자 승인으로 성공한 `JourneyBoard.candidates`와 `JourneyProposal.orderedRefs`는 1~5곳을 정본으로 한다. 0개와 6개 이상은 성공 보드/제안이 아니다. runtime mapper와 snapshot/transcript hydration의 기존 최대 5곳은 유지하며 기존 1~3곳 및 4~5곳 저장 데이터는 재작성·migration 없이 같은 순서로 재조회한다.

모든 참조가 비공개/삭제된 PROPOSAL은 기존처럼 outcome/summary를 유지하고 snapshot board=null, transcript board=null/proposal=null로 직렬화하며 빈 성공 보드를 만들지 않는다. 이 all-unavailable transcript와 OpenAPI oneOf 사이의 기존 차이는 #886에서 별도로 다루며, 이번 변경에서 일반 PROPOSAL의 둘다null 허용이나 다른 상태 정책을 넓히지 않는다. `pinnedRefs`, 저장 여정 전용 `SavedJourneyBoard`/candidateCount, legs, 근거 상한은 이 결정의 변경 대상이 아니다. 운영 OpenAPI 동기화는 #886의 별도 범위이고 배포하지 않는다.
