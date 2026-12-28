# 지도 여정 계획 디자인 제안

> 편집 기간은 [BE v0.3 1.1절](journey-planner-be.md)을 우선한다. 공동 플랜은 자동 만료되지 않고 플래너 초대 링크만 72시간 유효하다. 기존 지도 전용 임시방은 D6을 유지한다.


2026-12-16 · [Issue #1003](https://github.com/YRootLab/OnMaru-backend/issues/1003). 제품 설계 제안이며 기존 API·도메인 결정·운영 동작을 변경하지 않는다.

[Figma 화면과 디자인 시스템](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2) · [웹 시연](https://www.figma.com/proto/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?page-id=48%3A133&node-id=144-5&starting-point-node-id=144%3A5&scaling=scale-down) · [모바일 시연](https://www.figma.com/proto/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?page-id=48%3A133&node-id=144-1623&starting-point-node-id=144%3A1623&scaling=scale-down)

## 목적과 화면 흐름

지도에서 친구와 후보를 찾고, 이동과 체류 시간을 가늠해 방문 순서를 정하고, 저장 여정에서 다시 연다. 첫 시안의 흰 패널과 지도 구성을 유지했다. 강조색은 OnMaruFE의 `#FF5500`, 짙은 버튼은 `#C74000`이다. 제목과 브랜드는 Do Hyeon, 본문은 Figma에서 Spoqa Han Sans Neo 대신 사용할 수 있는 Noto Sans KR로 구성했다.

한 Figma 페이지에 편집용 보드 한 장과 웹·모바일 시작 화면을 둔다. 보드는 실행 없이 기본 화면과 교통 아이콘을 비교하는 용도다. 프로토타입에서는 선택한 날짜가 목록·계획표·대시보드·저장본에 반영된다. 화면별 검토 순서, 시연 범위와 제품 구현 조건은 [여행 플래너 PRD](journey-planner-v5-prd.md)를 따른다.

## 확인한 근거

| 근거 | 확인 내용 | 화면 연결 |
|---|---|---|
| [Map Collab OpenAPI](../../contracts/openapi/map-collab.openapi.yaml), `MapRoomController.java` | 방·목록·초대·가입·스냅샷·핀 추가/제거 계약 및 REST controller 존재 | 계획·초대·재연결 |
| [지도 정보 OpenAPI](../../contracts/openapi/map-info.openapi.yaml) | category·bbox·snapshot·cursor 기반 조회. 이 계약에는 keyword 검색이 없음 | 지도와 목록 |
| [R1 OpenAPI](../../contracts/openapi/r1.openapi.yaml) | canonical 장소 상세 `/api/v1/places/{placeId}` | 선택 장소 |
| [Journey OpenAPI](../../contracts/openapi/journey.openapi.yaml) | 저장 입력 `explorationId`, `baseVersion`, `title` | 저장 여정 연결 시 차이 |
| [도메인 규칙](domain-rules-and-backend-plan.md), [ADR-0020](../../decisions/0020-map-collab-room-state-in-memory.md) | added_seq 정렬·72시간 방·회원 협업·이벤트/멱등성 | 날짜·순서 기능의 확장 경계 |
| [FE-BE 추적표](../../specs/traceability/fe-be-traceability-matrix.md) | 기존 `/map` MAP-F001 탐색, MAP-F004 상세 계약 연결 | 신규 여정 기능 ID는 후속 승인 때 배정 |

#777과 #781은 GitHub 조회에서 CLOSED였다. 제공된 11월 계획의 선행 작업 목록을 현재 미완료 목록으로 그대로 취급하지 않는다. CLOSED는 이번 세션에서 운영 인증·실시간 E2E를 검증했다는 뜻이 아니다.

## 도메인 개선 제안

- D1: 후보의 방 단위 중복 방지는 유지한다. 방문 일정은 별도 `stopId`로 구분하고 같은 장소 재방문 정책을 결정한다. 기존 중복 핀 제약을 승인 없이 제거하지 않는다.
- D3: 후보 재핀은 맨 끝 정책을 유지하고 일정 순서만 별도 `orderKey` 또는 명시 순서로 관리한다. 정렬을 삭제·재추가로 구현하지 않는다.
- D6: 지도 전용 방은 72시간을 유지하고 공동 플랜은 기한 없이 편집한다. 저장본의 보존 기간·재편집·소유권·공유 원본과의 관계는 별도 결정한다.
- D2/D4/D5/D7/D8/D9/D10의 인증·권한·탈퇴·토큰·상한·서버 장소 스냅샷·시스템 이벤트 원칙을 유지한다. 영속 여정 도입 시 소유자 탈퇴와 공유 계획 보존 정책을 확장한다.

## API 개선 후보

최근 확장한 [방문·메모 명령과 개인 보관 계약](multi-day-visits-and-plan-export.md)에 중복 방문, 저장 시점의 버전, 충돌 대응과 수용 시나리오를 정리했다.

아래 경로는 신규 제안이며 현재 제공되는 API로 간주하지 않는다. 기존 `/map-rooms` 경로를 단순 이름 변경하지 않는다.

| 요구 | 제안 | 계약 핵심 |
|---|---|---|
| 지도 내 검색 | `GET /api/v1/place-search` | q·bbox·category·cursor·snapshot, p-ID와 좌표. 이전 검색 취소, 중복 제거, 0건/429/게시본 변경 처리 |
| 날짜·순서·시간 | `/api/v1/trip-plans/{planId}/stops`, `/commands` | stopId·placeId·day·startTime·duration·note, 여행 시간대·자정 경계와 미정 값 구분 |
| 동시 수정 | opId + baseRevision 명령 | 트랜잭션 후 이벤트·revision 발행. 충돌 시 최신 스냅샷+재적용. 재전송은 동일 결과 |
| 방에서 보관 | `POST /api/v1/map-rooms/{roomId}/trip-plan-exports` | Idempotency-Key·expectedSeq, 일관된 버전 저장. 만료/동시 변경 경합·저장 소유권 규정 |
| 이동 정보 | consumer-owned `RouteEstimatePort` | 제공자·도보 지원·국내 커버리지·약관 확인 후 별도 계약. 실패 때 추정값 창작 금지 |

기존 `POST /saved-journeys`는 AI exploration 저장 계약이다. roomId를 기존 explorationId 필드에 넣지 않는다. 별도 영속 계획 또는 명시적 source 타입을 갖는 후속 버전·adapter를 검토한다. API 명칭과 저장 모델은 제안 단계다.

외부 길찾기를 채택하면 timeout·retry·rate limit·idempotency·pagination·응답 검증·관측 계약을 정해야 한다. 현재 Figma 연결선은 방문 순서일 뿐 실제 도로 경로가 아니다. 장소 배치·인원·날짜는 시연 데이터이며 공급자 API나 실제 좌표를 검증하지 않았다.

## 컴포넌트·반응형·상태 계약

검색 입력은 입력/초기화/로딩/0건/실패/추가 로드 상태를 갖는다. Enter 검색, Escape 닫기, 결과 키보드 탐색과 aria-live 안내를 정의한다. 일정 행은 번호·장소·시간·작성자·더보기로 구성하며 드래그와 동등한 위로/아래로 액션을 제공한다. 삭제 실패 시 복원하고 충돌 시 최신 상태를 확인하도록 한다.

날짜 탭은 하나만 선택된다. 모바일 패널은 접힘/중간/확장 상태와 키보드 열림 상태를 정의하고 검색어·날짜·선택 장소를 보존한다. 390/420px은 지도+하단 패널, 700/900px은 접을 수 있는 패널 배치를 제안한다. 실제 Figma 프레임은 1440×940, 390×844이며 다른 폭에서의 브라우저 측정은 하지 않았다.

저장은 대기/성공/실패, 초대는 발급/복사/상한/만료/철회 실패, 연결은 정상/재연결/재인증/종료를 구분한다. 재연결 때 마지막 확인 데이터를 보여주고 편집을 잠근다. 로그인 복귀 후 원래 문맥을 복구한다. 초대 토큰은 발급 직후 복사 가능하고 DB에는 해시만 보관한다.

터치 목표 44px 이상, 2px 포커스 링, 본문 대비 4.5:1 이상을 구현 수용 기준으로 둔다. 상태 전환은 140–180ms, 패널은 220ms 이내 제안이며 reduced-motion에서는 즉시 전환한다. Figma 프로토타입은 즉시 이동을 사용한다. 웹 접근성·실제 포커스·모션 감소 지원은 FE 구현 후 검증해야 한다.

라이브러리는 Simple Design System의 검증된 Button·Search를 재사용했다. UI UX Pro Max 고정 checkout의 디자인 시스템 검색을 실행했고 첫 여행 검색의 랜딩/태국 글꼴 추천은 부적합하여 productivity dashboard minimal 검색의 Flat Design·절제된 전환 원칙을 참고했다. 파스텔 팔레트와 한국어 글꼴은 사용자 방향에 맞춰 별도 선정했다. taste-skill은 고정 캐시의 레이아웃 원칙만 reference-only로 참고했다. 외부 소스를 제품 코드에 복제하지 않았다.

## 후속 실행과 검증

계약·도메인 승인 → 영속 일정 스키마와 `docs/database/schema.md` 동시 변경 → 순서/날짜 명령 → 스냅샷·WS → 저장 연결 → FE 계약 테스트 순서로 진행한다. 신규 모듈 분리는 ADR-0003 경계를 검토한 뒤 결정한다.

수용 테스트는 동시 정렬, 중복 opId, 저장 중 변경, 만료 경합, 자정/시간대, 회원 탈퇴, 초대 상한, 재시작·RESUME를 포함한다. 이번 작업은 기획 문서와 Figma만 바꾸므로 Java/Python 런타임 테스트로 기능 구현 완료를 주장하지 않는다. 구조 검수·최소 글자 크기·프레임 넘침과 저장된 프로토타입 연결을 확인하고 저장소 문서 검증 결과는 handoff에 기록한다.
