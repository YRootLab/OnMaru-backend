# 여행 플래너 BE 상세 설계와 FE 연동 규약

2026-12-23 · [#1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) · [Figma 144:2](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2) · [FE 기획 C1~C27](journey-planner-fe.md)

**설계 기준안 v0.3**. 기존 방 하나에 공동 초안 하나를 둔다. 여행 일정의 모든 쓰기는 Spring REST에서 처리한다. 기존 방 WebSocket은 커서·접속 상태와 변경 알림에 재사용한다. 한 번 만든 공동 플랜은 72시간이 지나도 편집할 수 있다. 플래너의 초대 링크는 발급 후 72시간 동안만 쓴다. 내 플랜에 저장한 개인 사본은 독립적으로 읽는다.

| 찾는 자료 | 사용 방법 |
|---|---|
| [기존 방 OpenAPI](../../contracts/openapi/map-collab.openapi.yaml) · [기존 WS v1](../../contracts/schemas/map-collab-ws-message.schema.json) | 방 생성·초대·가입·핀·커서. MAP 기존 경로와 DTO 유지. PLANNER 방 응답 확장은 1.1절 참고 |
| [플래너 OpenAPI 3.1](planner-draft/planner.openapi.yaml) | 신규 18개 operation의 path, header, body, 필수·nullable, 응답 예시. FE 목업에 사용. 실제 서버에는 미등록 |
| [WS 확장 스키마](planner-draft/planner.ws.schema.json) · [C1~C3 예시](planner-draft/examples.json) | 협상한 연결에서 서버 5종·클라이언트 1종. 정상·충돌·재시도를 서로 독립된 테스트로 재생 |
| [PostgreSQL 모델](planner-draft/model.sql) · [제약 테스트](planner-draft/check.sql) | 제안 테이블 13개와 제약·인덱스. 격리 DB 검증용. Flyway와 운영 계약은 변경하지 않음 |

이 문서는 [이전 제안](multi-day-visits-and-plan-export.md)의 PLAN-01~07을 구체화한다. 이전 안의 expectedSeq 저장 조건, 임대 토큰, 성공 응답, 메모 별도 명령 형식은 아래로 대체한다. 기계 판독 파일이 필드와 타입 기준이고 본문은 여러 필드 사이의 규칙을 정한다. 승인 전까지 기존 API와 [DB 정본](../../database/schema.md)은 유지한다.

**개발 전 우선 확인** · 8절에서 화면별 추가 규칙과 미지원 기능을 확인한다. FE 6~9절의 협의안과 묶어 검토한다.

<a id="planner-engine"></a>

## 핵심 설계 · 예약을 지키면서 일정을 다시 짜는 방법

**개발 목표는 “한옥마을을 어디에 넣으면 예약을 지킬 수 있지?”에 답하는 것이다.** 수동 이동, 지도마루에서 담기, 온이 추천을 모두 같은 시간 계산과 편집 검증으로 연결한다. 동료가 중간에 체류 시간을 늘려도 예약은 보존하고 대안을 제시한다. [FE 화면·공동 검증](journey-planner-fe.md#planner-experience)과 [C23 목업](planner-draft/schedule-c23.json)을 처음부터 함께 사용한다.

v0.3의 18개 API와 13개 테이블을 이용하는 제안이다. 아래 계산기는 독립 실험이고 Spring·React 구현과 정책 승인은 남아 있다. 지도 공간 조회 실험은 [부록 성격의 9절](#viewport-be)에 분리했다.

### 1단계 · 하루를 계산 가능한 입력으로 만들기

`dayId`마다 순서가 있는 방문과 인접한 두 방문 사이의 이동을 한 번에 읽는다. 시작 고정값, 체류, 이동 시간, 비용이 원본이다. 도착·출발·대기·일별 합계와 추천 위치는 파생값이다. 날짜별 추천이나 드래그 시도마다 DB 행을 만들지 않는다. 초안의 `fixedStartMin`은 사용자가 정한 약속 시각이다. 업체 예약의 진위나 영업 여부는 보장하지 않는다.

- 순방향 계산은 첫 고정 시각 또는 10시부터 시작한다. 직전 종료와 이동의 합이 다음 고정 시작보다 빠르면 차이는 대기다. 늦으면 그 방문과 지각한 분을 반환한다. 종료 24시는 허용하고 다음 날로 자동 이월하지 않는다.
- 미정 이동이 끼면 다음 고정 시작 전까지 시각을 미정으로 둔다. 고정 방문에서 다시 계산해도 앞 구간의 정시 도착 여부와 하루 총 대기는 미정이다. 확인된 0분과 구분한다. 미정인 일정을 저장할 수 있어도 추천 결과에서 ‘예약에 맞음’으로 분류하지 않는다.
- 후보를 만드는 동안 다른 날로 옮길 방문은 원본에서 가상으로 한 번 빼고, 새로 이웃이 된 두 장소의 이동도 확인한다. 같은 날이면 제거 후의 순서에서 탐색한다. 원래 자리와 같은 후보는 제외한다. 비용·팀 메모·방문 ID는 그대로 가져간다.

### 2단계 · 가능한 자리를 빠르게 찾기

가장 단순한 기준 구현은 빈칸마다 장소를 삽입해 그날을 처음부터 계산한다. 비교할 구현은 날짜별로 앞에서 한 번, 뒤에서 한 번 훑어 각 방문이 **가장 늦게 시작해도 되는 시각**을 구한다. 사용자가 고른 체류와 방향별 이동 시간이 알려진 자유 시작 방문 한 곳이 대상이다.

```text
마지막 방문의 시작 한계 = 1440 − 마지막 체류
방문 i의 시작 한계      = 다음 방문의 최종 허용 시작 − 다음까지 이동 − 현재 체류
최종 허용 시작           = 고정 방문이면 고정 시각, 나머지는 시작 한계
후보 시작               = 앞 방문 종료 + 들어오는 이동   (맨 앞은 600)
후보 종료 한계          = 뒷 방문 최종 허용 시작 − 나가는 이동   (맨 끝은 1440)
여유                    = 후보 종료 한계 − 후보 시작 − 후보 체류
```

고정 시각이 시작 한계를 넘거나 기존 순방향 계산이 실패하면 먼저 원본 충돌을 표시한다. 여유가 0이면 정각 도착이다. 음수면 해당 자리를 제외한다. 삽입 위치의 앞뒤 방문을 잇던 직행 이동은 새 두 구간으로 교체한다. **후보별 여유는 뒤 일정 전부를 지킬 수 있는 한계**다. 실제 첫 지각 대상과 지각 시간은 선택 위치를 순방향으로 재계산해 안내한다.

시간표가 확정된 n개 방문과 k개 후보에 대해 매번 다시 계산하는 상한 O(nk)를 사전 계산 O(n)과 후보 판정 O(k)로 줄이는 가설이다. 외부 이동 시간 탐색, 권한 검증과 최종 결과 조립 비용은 별도다. FE가 기존 방문 시각의 변동 개수로 순위를 매길 때는 통과한 후보마다 다시 순방향으로 계산한다. 가능한 자리가 많으면 전체 정렬까지의 비용은 여전히 커질 수 있다. 미정 구간·고정된 신규 방문·여러 장소 묶음은 일반 계산 경로를 쓴다.

**이동 시간은 어디서 얻는가.** 1차는 본인이 확인한 수동 입력과 동일 방향·동일 장소 쌍·같은 수단의 유효한 기존 구간만 쓴다. 역방향을 복사하거나 직선거리로 분을 확정하지 않는다. 두 구간을 모르면 ‘이동 시간 확인 필요’로 남긴다. 여행 전체 자동 추천은 이동 시간 출처와 호출 예산을 합의한 후에만 활성화한다. 계산 실험은 모든 후보의 이동 시간을 합성해 제공했다.

### 3단계 · 선택한 위치의 변경만 미리보기

| 입력 | 다시 계산하는 범위 | 그대로 두는 부분 |
|---|---|---|
| 체류·구간 시간 수정 | 해당 날짜에서 첫 변경부터 뒤의 시각·대기와 합계. 최초 구현은 하루 전체를 계산한다 | 다른 날짜의 시간표 |
| 하루 안에서 순서 변경 | 두 위치 주변의 끊어진 구간과 바뀐 순서. 시작·종료 및 임대 영향은 하루 기준으로 검사 | 같은 방향으로 유지된 인접 구간 |
| 7일차 → 8일차 이동 | 원본·대상 두 날짜를 같은 스냅샷에서 읽고 두 주의 합계를 갱신 | 나머지 날짜의 계산 결과 |
| 비용만 변경 / 메모만 변경 | 비용은 해당 날짜 금액·입력 수, 메모는 해당 방문 본문과 검토 버전 | 시각 계산과 경로. 메모는 dayVersion이 그대로여도 상세를 무효화한다 |
| 기간 변경 | 보존·삭제·신규 날짜와 주 경계, 팔레트 순서. 삭제 전 영향 검토 | 유지한 dayId와 방문의 관계 |

`previewPlan`과 `editPlan`은 동일한 순수 계산 함수를 부른다. 미리보기는 읽기 전용, 확정은 4.1절의 잠금·버전·임대 재검사 뒤 계산한다. 처음에는 두 날짜까지 통째로 다시 계산하는 방식을 기준으로 삼는다. 부분 계산을 추가할 때는 이후 방문과 구간이 동일하고 다음 고정 방문의 도착 가능성·대기 차이까지 처리한 뒤에만 시각 전파를 멈춘다. 순번·합계·버전 반영을 생략하지 않는다.

현재 계약에서는 FE가 읽은 날짜 안에서 후보를 좁히고 **선택한 하나만** preview로 보낸다. 전체 여행을 훑으려고 `/preview`를 359번 호출하지 않는다. 전 기간 검색은 후속 제안이다. 필요할 때만 서버가 한 스냅샷에서 후보를 비교해 상위 세 곳의 dayId·anchor·입력 가정·atRevision을 반환하는 읽기 API를 별도 검토한다. 현재 OpenAPI에는 포함하지 않는다.

### 4단계 · 동료가 바꾼 일정과 내 의도를 함께 보존하기

C23은 C1과 독립인 예제다. 둘째 날 12:20~13:00 다도 체험이 있고 한옥마을의 체류는 60분이다. 모의 이동 시간은 시장→다도 10분, 시장→마을 10분, 마을→다도 20분, 다도→마을 10분이다.

| 단계 | FE가 보낸 요청과 서버 판단 | DB에서 확인할 조건 |
|---|---|---|
| `before → preview` | R41에서 남부시장 10:40 종료. 마을 10:50~11:50, 다도 장소에 12:10 도착. 10분 여유 | preview 200. 쓰기·이력 0건 |
| `remote → stale` | B의 시장 체류 60→80분 확정으로 R42, 둘째 날 v3→4. A가 옛 preview의 명령을 확정하면 409 DAY_VERSION_CONFLICT | B 변경 유지. A의 첫날 방문 삭제 0건 |
| `conflict` | 최신 버전으로 같은 자리 재검토. 11:10~12:10 관람 뒤 12:30 도착. 422 INVALID_SCHEDULE | A의 변경·이벤트 0건. 동료가 늘린 20분 보존 |
| `alternative` | 다도 다음을 새 opId로 미리보기. 마을 13:10~14:10. 승인하면 이 명령을 그대로 확정 | 중간 추가 변경이 없으면 R43. 같은 요청 재전송 시 같은 영수증, 양쪽 일자 각 +1, 이벤트 1건 |

422의 `details` 확장 제안은 `reason=FIXED_START`, `stopId`, `earliestMin=750`, `deadlineMin=740`, `lateByMin=10`이다. 기존 Error가 허용하는 선택 필드다. 고정 시각을 풀지 않고 이 정보를 보여 준다. 필드가 빠지면 시간을 추측하지 않고 해당 날짜를 다시 연다. 오래된 버전에 시간 계산 오류가 겹치면 버전 충돌을 먼저 해결한다.

커밋 전 권한·임대·관련 날짜 버전을 다시 확인한다. 다른 날의 독립 변경은 허용하되 검토와 보관에는 여행 전체 버전을 쓴다. 접속자는 1개의 플랜 방을 구독한다. 날짜 탭 이동은 개인 상태다. 확정된 하나의 변경에서 두 dayId를 함께 발행한다. 한쪽만 읽힌 중간 상태를 상대에게 완료로 보여주지 않는다.

### 5단계 · 성능보다 먼저 확인할 정답과 비교 실험

저장소 루트에서 `python3 docs/planning/map-collab/planner-draft/schedule_replay.py`로 [일정 계산 실험](planner-draft/schedule_replay.py)을 실행한다. C1·C2, 예약 충돌, 미정 이동, 자정 종료와 C23의 200·409·422·200 목업을 대조한다. 이어서 시드 1003으로 60일 299방문에 60분짜리 마지막 1곳을 추가한다. 각 날의 시작·끝과 빈 날을 포함해 359자리다.

| 합성 분포 | 가능한 자리 | 매번 순방향으로 방문을 검사한 횟수 | 사전 방문 계산 + 자리 판정 | 가능 여부 불일치 |
|---|---:|---:|---:|---:|
| 59일 × 5곳, 마지막 날 4곳 | 64 / 359 | 1,910 | 598 + 359 | 0 |
| 50일 비움, 9일 × 30곳, 하루 29곳 | 69 / 359 | 5,698 | 598 + 359 | 0 |

비교 기준은 충돌이 발견되면 일찍 끝낸다. 방문 검사와 자리 판정은 비용이 다르다. 위 숫자는 합성 데이터의 연산 횟수이며 지연 시간 개선율은 미측정이다. 실제 방문 300개일 때는 추가를 막고 기존 방문 이동만 허용한다.

**BE 포트폴리오 실험 순서**. 동일한 일정으로 ① 여행 전체 재계산과 영향 날짜만 계산 ② 해당 날짜에서 모든 후보 재계산과 양방향 계산 ③ 단독 편집과 20명 동시 편집을 각각 비교한다. 저장 결과와 첫 오류 대상, 요청별 SQL·잠금 대기·계산 CPU·p95·롤백과 중복 이벤트 수를 남긴다. 5절 B1~B5의 환경과 반복 조건을 따른다. 후보가 하나뿐인 일반 이동에는 별도 사전 계산을 생략한다. 시간 차이가 작으면 단순한 하루 계산을 유지한다.

## 1. 기존 코드에서 확인한 위험과 선행 조건

| 근거 | 관찰 | 적용안과 회귀 검사 |
|---|---|---|
| [방 생성](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/CreateMapRoomUseCase.java) · [JDBC](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/persistence/mapcollab/JdbcRoomRepository.java) | 방·최초 회원·생성 이벤트와 최초 초대가 별도 커넥션에서 커밋된다. 초대 실패 시 방만 남을 수 있다 | 기존 경로를 유지하고 생성 두 단계를 한 DB 트랜잭션으로 묶는다. 두 번째 INSERT 실패 시 방까지 0건인지 검증. 수동 commit 메서드 위에 @Transactional만 더해도 묶인다고 가정하지 않는다 |
| [초대 발급](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/IssueMapRoomInviteUseCase.java) · [가입](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/JoinMapRoomUseCase.java) · [RoomActor](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/runtime/RoomActor.java) | 초대·가입에서 actor 순번을 읽고 DB만 전진시키는 경로가 있다. 인원·초대 수 검사도 잠금 전이다 | 생성 seq 2 → 초대 3 → 핀 4를 검증. 지금은 핀이 3을 재사용할 위험이 있다. 기존 방 명령 전체가 방 행 잠금 후 DB에서 순번을 할당하고 커밋 뒤 actor를 갱신한다. 19명에서 두 명 동시 가입, 초대 4개에서 동시 발급 시 각 1건만 성공 |
| [WS handler](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabWebSocketHandler.java) · [snapshot](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/GetMapRoomSnapshotUseCase.java) | 재생은 일부 방 이벤트만 전달한다. 핀 목록과 순번도 별도 호출로 읽는다. heartbeat의 60초 초과 분기는 로그만 기록한다 | 방 seq가 뛰어도 플랜 누락으로 간주하지 않는다. 한 lock에서 핀과 lastSeq를 복사한다. ping 송신·실제 close·세션 정리를 통합 테스트한다 |
| [DTO](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/dto/MapCollabDtos.java) · [초대 철회](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/RevokeMapRoomInviteUseCase.java) | 발급 응답은 token, shareUrl, expiresAt이고 철회 경로에는 inviteId가 필요하다 | FE가 ID를 추측할 수 없다. 철회 UI 출시 전 생성·발급 응답에 inviteId를 추가하고 재진입용 목록을 설계한다. 철회는 이미 가입한 멤버를 내보내지 않는다 |
| [만료 정리](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/scheduling/mapcollab/MapRoomExpirySweeper.java) · [ADR-0020](../../decisions/0020-map-collab-room-state-in-memory.md) | 기본 30초 간격, 최대 50방씩 종료한다. ADR 상태는 proposed다 | 만료 검사는 스위퍼와 독립한다. 만료 처리도 방 잠금 후 마지막 순번을 다시 읽는다. 상태 변경 성공 시에만 종료 이벤트를 쓰고 커밋 후 연결을 닫는다 |

위 표는 코드 검토로 찾은 위험이다. 실제 서버 장애를 재현한 결과와 구분한다. 기존 방 쓰기 보강은 신규 초안 기능 공개 전에 해결한다.

### 1.1 편집 기한과 초대 기한을 분리한다

**공동 플랜은 여행 전·중·후 모두 편집할 수 있다.** 일정을 한 달 전에 만들거나 여름 여행을 겨울로 미뤄도 원본·참여자·방문 ID가 유지된다. 출발일을 넘기거나 마지막 접속에서 72시간이 지나도 읽기 전용으로 바꾸지 않는다. 소유자가 삭제하거나 접근권이 사라진 경우에는 편집할 수 없다.

| 대상 | 제안 | 만료·종료 시 처리 |
|---|---|---|
| 지도 전용 임시방 MAP | 기존 생성 후 72시간 유지 | 기존 종료 처리. 임시방을 만들고 플랜 생성을 끝내지 않은 경우 포함 |
| 공동 원본 PLANNER | `expires_at = NULL`. 단순 미접속, 여행 종료, 개인 사본 저장으로 닫히지 않는다 | 현재 회원은 `GET /me/trip-plans`에서 계속 편집한다. 회원 권한은 매 요청 재검사한다 |
| 초대 링크 | 발급 후 72시간까지 신규 가입 가능. MAP만 방 만료 시각과 비교해 더 짧은 쪽 적용 | `now >= expiresAt`이면 신규 가입 거절. 발급·철회·재발급이 기존 참여자의 멤버십에 영향을 주지 않는다 |
| 소켓·커서·편집 임대 | 접속 중에만 유지. 30초 임대는 활성 탭에서 갱신 | 세션 종료 후 재인증·재접속한다. 원본 유지 비용과 연결 유지 비용을 분리한다 |
| 개인 보관본 | 선택한 revision의 개인 사본 | 원본 수정·공유 종료로 덮어쓰지 않는다. 새 버전 저장은 명시적 동작이다 |

**생성과 재진입**

1. 플래너에서 새 여행을 만들면 전용으로 새 임시방을 만들고 곧바로 createPlan을 호출한다. 임시방 생성 응답의 초대 링크는 노출하지 않는다. 기존 지도방에서 장소를 가져올 때는 선택한 장소만 새 플랜으로 가져온다.
2. 방을 잠근 뒤 기존 createPlan 영수증이 있으면 권한과 지문을 확인하여 먼저 재생한다. 최초 전환은 유효한 MAP, OWNER 본인만 가입, 활성 핀·다른 접속 없음이 조건이다. 충족하지 않으면 `409 ROOM_NOT_PRIVATE`로 기존 방을 유지한다. 이미 만료됐다면 `410 ROOM_EXPIRED`다.
3. 같은 트랜잭션에서 임시 링크를 전부 철회하고 방을 PLANNER로 전환한다. expires_at을 null로 바꾸고 플랜·날짜·생성 이벤트를 기록한다. 한 단계라도 실패하면 롤백한다. 철회 이벤트는 기존 방 순번을 사용한다. 커밋 후 기존 actor를 폐기해 예전 만료 시각이 남지 않게 한다. 새 초대는 사용자가 요청할 때만 발급한다.
4. `listMyPlans`는 활성 PLANNER와 현재 멤버십을 JOIN하고 제목, 기간, 역할, 최신 revision, updatedAt을 반환한다. 원본 수정 시 updated_at도 갱신한다. 커서·조회·접속은 순서를 바꾸지 않는다. 목록은 개인 사본 조회와 독립적이다. 재입장에는 초대 토큰이 필요 없다.
5. 초대 당시 고지 문구는 ‘링크는 72시간 동안 유효해요. 참여한 사람은 공유가 끝날 때까지 함께 편집할 수 있어요.’로 한다. 장기 공유 공개 전에 OWNER의 참여자 제거와 MEMBER의 나가기, 원본 삭제 시 확인 절차를 반드시 별도 계약으로 확정한다. 권한 회수 시 방 잠금 → 멤버십 제거 → 해당 임대·연결·캐시 정리 순으로 처리하고 이전 링크 재사용을 막기 위해 남은 링크를 철회한다. 기존 개인 사본은 원격 회수되지 않음을 고지한다.

**배포와 운영 조건**

- [현재 Room](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/domain/Room.java)은 expiresAt을 필수로 받고 [기존 WS](../../contracts/schemas/map-collab-ws-message.schema.json) WELCOME도 문자열만 허용한다. SQL만 바꾸면 안 된다. 신규 플래너용 방 상세·가입 요청은 `X-Onmaru-Planner: 1`, WS는 `?planner=1`로 구분하고 해당 WELCOME.room.expiresAt과 REST 방 expiresAt만 nullable로 확장한다. CORS 허용 헤더·FE 타입·JDBC null 매핑·만료 비교와 임대 종료 계산을 함께 변경한다. 초대 expiresAt은 항상 필수다. 기존 MAP 전용 목록에는 PLANNER를 섞지 않는다. 구버전 클라이언트의 PLANNER 접근은 가입 전 차단하고 업데이트 안내를 제공한다.
- [기존 스위퍼](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/scheduling/mapcollab/MapRoomExpirySweeper.java)가 먼저 후보를 읽었더라도, 반드시 잠금 획득 후 `room_kind='MAP' AND status='ACTIVE' AND expires_at <= clock_timestamp()`를 다시 검사한다. 조건부 갱신 0건이면 종료 이벤트·세션 종료·캐시 제거도 0건이다. 먼저 만료된 방은 전환하지 않는다.
- 기존 방은 기본 MAP으로 남긴다. 플래너는 DB만 장기 유지한다. 다중 접속이 없어지면 진행 요청과 재진입 경합을 보호한 후 유휴 actor를 제거한다. 무기한 프로세스 상주와 주기적 연장 작업은 필요 없다. 장기 이벤트 이력·영수증 저장량을 관측하고 별도 보존 정책 합의 전에는 임의로 삭제하지 않는다.
- 신규 쓰기 플래그는 모든 서버와 해당 FE가 nullable 시각을 읽을 수 있게 된 뒤 켠다. 롤백 시 새 플랜 생성을 끄고 호환 읽기는 유지한다. 기존 정본과 런타임은 아직 D6을 적용한다. 회원 제거·나가기·삭제 API와 구버전 격리 검증은 이번 설계안의 미구현 출시 조건이다.

### 1.2 방 진입과 유지

```text
로그인 → 내 플랜 원본 목록 또는 초대 가입 → 방 상세와 초안 ID 확인
       → 기존 WS 연결 + PLAN_READY 대기 → 주간 상세와 임대 목록 조회
       → 버퍼에 남은 상위 revision 반영 → 공동 편집
       → 전체 검토 → 개인 보관 → 방이 닫혀도 내 플랜에서 읽기
```

- [기존 controller](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/MapRoomController.java) 기준 기본 경로는 `/api/v1/map-rooms`다. GET `/mine`은 활성 방 목록, POST 루트는 본문 없이 201과 room·invite를 반환한다. 신규 플랜은 이 방 아래에 만든다. 두 REST 호출을 하나의 원자적 호출처럼 보이지 않게 한다. 초안 생성 실패 시 같은 방에서 재개한다.
- 기존 방 POST에는 opId가 없다. 응답 유실 시 자동 재호출을 금지하고 `/mine`에서 사용자가 기존 방을 고르도록 한다. 원문 초대 토큰은 재조회할 수 없으므로 필요할 때 새 링크를 발급한다. 방 생성 자체의 자동 재시도 보장은 후속 계약 과제다.
- POST `/joins`에 `{ "token": "…" }`을 전송한다. 이미 가입한 회원은 alreadyMember로 복귀한다. GET `/{roomId}`은 멤버와 online, GET `/{roomId}/snapshot`은 lastSeq와 pins다. POST `/{roomId}/invites`는 참여 회원, DELETE `/{roomId}/invites/{inviteId}`는 발급자 또는 OWNER다. 방 ID만으로 가입하지 않는다.
- [상한](../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/domain/MapCollabLimits.java)은 방당 회원 20, 활성 초대 5, 핀 100, **방과 회원 조합당** WS 3개다. 정원은 오프라인 회원도 센다. 임시방 링크는 방 종료를 넘기지 않는다. 후보 핀 POST `/{roomId}/pins`는 opId·placeId, DELETE `/{roomId}/pins/{pinId}?opId=…`. 플랜 방문 추가는 핀 추가와 별개이고 두 요청을 동시에 보내지 않는다.
- OWNER만 최초 생성·제목·기간·색상 설정을 담당하는 안이다. MEMBER와 OWNER 모두 방문 편집, 팀 메모, 검토, 자기 계정 보관이 가능하다. 초대받은 사람에게 초안이 없으면 ‘방장이 일정을 준비 중이에요’를 표시한다. 멤버 강퇴·소유권 이전·방 연장·수동 종료 API를 기존 기능으로 전제하지 않는다.
- CLOSED면 접근을 거절한다. 시간 만료는 MAP에만 적용한다. 공동 플랜 화면에는 만료 카운트다운을 두지 않는다.
- 연결 0개여도 방은 유지한다. 단일 Spring 인스턴스에서 시작한다. 메모리에는 연결·커서·포커스·방문 ID·핀 캐시만 두고, 재시작 시 DB에서 재구성한다. PLANNER 공개 전 유휴 actor 회수와 재진입 검증을 마친다. 신규 임대는 재시작 시 죽은 세션을 종료 처리하고 회수한다. 다중 인스턴스 전환 전 방별 단일 소유권·세대 검증·노드 간 알림 전달을 별도 검증한다.

## 2. ERD와 저장 경계

[스키마 가이드](../../backend_schema_design_guide.md), [V020](../../../apps/spring-api/src/main/resources/db/migration/baseline/V020__346_catalog_public_place_ids.sql), [V058](../../../apps/spring-api/src/main/resources/db/migration/baseline/V058__map_collab_schema.sql)을 기준으로 한다. 그림은 주요 연결을 보이고 열의 자료형·NULL·키·CHECK·삭제 규칙은 model.sql에 모두 둔다. 기존 room_id, member_id, 공개 placeId를 재사용한다.

```mermaid
erDiagram
    identity_members ||--o{ map_room_members : joins
    map_rooms ||--o{ map_room_members : admits
    map_rooms ||--o{ map_room_pins : contains
    catalog_place_public_ids ||--o{ map_room_pins : identifies
    map_rooms ||--o| trip_plans : hosts
    trip_plans ||--|{ trip_days : spans
    trip_plans ||--o{ trip_custom_places : defines
    trip_days ||--o{ trip_stops : orders
    catalog_place_public_ids o|--o{ trip_stops : catalog
    trip_custom_places o|--o{ trip_stops : custom
    trip_stops ||--o| trip_memos : carries
    map_rooms ||--o{ map_room_sessions : connects
    identity_members ||--o{ map_room_sessions : opens
    map_room_sessions ||--o{ trip_leases : holds
    identity_members ||--o{ trip_leases : edits
    identity_members o|--o{ trip_events : submits
    trip_stops ||--o| trip_leases : protects
    trip_stops ||--o| trip_legs : departs
    trip_stops ||--o| trip_legs : arrives
    trip_plans ||--o{ trip_events : publishes
    identity_members ||--o{ trip_exports : owns
    trip_exports ||--|{ trip_export_versions : preserves
    trip_export_versions ||--o{ trip_export_receipts : confirms
    trip_export_versions ||--o{ diary_jobs : inspires
    identity_members ||--o{ diary_months : budgets
    diary_months ||--o{ diary_jobs : reserves
    map_rooms {
        uuid id PK
        text room_kind
        timestamptz expires_at
    }
    trip_plans {
        uuid id PK
        uuid room_id FK,UK
        text room_kind FK
        text title
        date start_date
        date end_date
        text time_zone
        text[] palette
        int8 revision
        int8 meta_version
        timestamptz created_at
        timestamptz updated_at
    }
    trip_days {
        uuid id PK
        uuid plan_id FK
        date service_date
        int8 day_version
    }
    trip_custom_places {
        uuid id PK
        uuid plan_id FK
        varchar name
        text kind
        numeric lat
        numeric lng
    }
    trip_stops {
        uuid id PK
        uuid plan_id FK
        uuid day_id FK
        int4 position
        varchar place_public_id FK
        uuid custom_place_id FK
        text catalog_name
        numeric catalog_lat
        numeric catalog_lng
        int4 stay_min
        int4 fixed_start_min
        int8 cost_krw
        int8 stop_version
    }
    trip_legs {
        uuid day_id FK
        uuid from_stop_id FK,PK
        uuid to_stop_id FK,UK
        text mode
        int4 travel_min
    }
    trip_memos {
        uuid stop_id FK,PK
        varchar body
        int8 memo_version
    }
    trip_leases {
        uuid stop_id FK,PK
        uuid holder_id FK
        uuid session_id FK
        uuid lease_id UK
        timestamptz expires_at
    }
    trip_events {
        uuid plan_id FK,PK
        int8 revision PK
        uuid op_id
        uuid actor_id FK
        text kind
        bytea request_fingerprint
        jsonb receipt
        uuid[] changed_day_ids
        bool meta_changed
        timestamptz created_at
        timestamptz published_at
        int4 attempts
        timestamptz next_attempt_at
    }
    trip_exports {
        uuid id FK,PK
        uuid owner_id FK
        uuid source_plan_id
        int8 current_version FK
        timestamptz updated_at
    }
    trip_export_versions {
        uuid export_id FK,PK
        int8 version PK
        int8 source_revision
        int4 schema_version
        jsonb snapshot
        timestamptz created_at
    }
    trip_export_receipts {
        uuid owner_id FK,PK
        uuid op_id PK
        bytea request_fingerprint
        uuid export_id FK
        int8 version FK
    }
    diary_months {
        uuid owner_id FK,PK
        date month_kst PK
        int4 reserved
        int4 used
    }
    diary_jobs {
        uuid id PK
        uuid owner_id FK
        date month_kst FK
        uuid op_id
        bytea request_fingerprint
        uuid export_id FK
        int8 version FK
        text state
        int4 generation
        timestamptz expires_at
        jsonb result
        timestamptz created_at
    }
```

### 저장할 값과 계산할 값

| 모델 | DB 제약 | 같은 트랜잭션에서 서비스가 검증할 사항 |
|---|---|---|
| trip_plans, trip_days | 방당 하나, 날짜당 하나. 시작과 끝 포함 1~60일, 서울 시간, 7색 | 빈 날짜도 누락 없이 만든다. 기존 날짜의 dayId는 유지하고 신규 일자의 version은 1이다. 순번과 색상 인덱스는 날짜 차로 계산한다. 활동 중 일정은 플랜당 300방문 상한 제안 |
| trip_custom_places, trip_stops | 카탈로그 ID와 직접 장소 중 정확히 하나. 계획과 날짜·장소의 복합 FK. 날짜별 position 지연 유일 제약 | 카탈로그 이름·좌표는 서버가 가져와 보존. 직접 장소는 이름, 유형, 선택 좌표만 수신. 한쪽 좌표만 오면 거절. 직접 장소 변경은 새 사본으로 연결하고 참조가 없어진 것은 정리한다. 재방문은 별도 stopId |
| trip_legs | 두 끝 모두 같은 날짜 FK, 각 방문당 진입과 진출 각각 최대 1개, 자기 연결 금지 | 일자별 position이 1..N인지 확인하고 정렬된 인접 쌍의 집합과 실제 구간 집합을 비교한다. N−1개만 검사하면 고리와 누락을 놓친다. 다른 날로 이동 전 원본 구간을 먼저 제거한다 |
| trip_memos, trip_leases | 각 stop_id 한 행. 삭제 시 FK cascade, 임대는 기존 map_room_sessions 참조 | 최초 메모 없음은 version 0, 첫 기록 1, 지우기는 null과 증가한 버전 유지. 세션의 방·회원·유효 연결을 대조한다. 임대 소유자의 이름은 room 상세와 조합한다 |
| trip_events | PK(plan_id,revision), UNIQUE(plan_id,op_id), 미발행 부분 인덱스 | 1번 생성부터 변경당 1행. 영수증과 발행 대기, 변경 기록이 같은 변경을 공유한다. 성공 응답 data만 보관하며 본문·대화·위치·임대 증명은 넣지 않는다 |
| trip_exports, trip_export_versions, trip_export_receipts | 회원·원본당 1개, 버전별 불변 스냅샷, 동일 원본 revision 중복 방지, 현재 포인터는 지연 FK | source_plan_id는 방 삭제와 독립된 출처 값이다. 검토 결과 전체를 서버에서 복사한다. version은 1부터 증가. 동일한 여행을 각자 따로 보관한다. 버전 본문은 INSERT만 허용하고 변경은 새 버전 발행으로 제한한다 |
| diary_months, diary_jobs | 소유자·한국 월별 used + reserved ≤ 3, 회원별 opId 유일, 작업과 해당 소유자의 보관 버전 연결 | 후속 기능이다. 기존 [월 크레딧 논의](../../decisions/adr-897-monthly-credit-ledger.md)와 중복 차감 여부 확정 후 활성화한다 |

**삭제와 보존** — 닫힌 방은 즉시 접근 차단한다. CLOSED 전환과 물리 삭제는 다르다. 공동 원본은 시간 경과로 제거하지 않는다. 명시적 삭제 시점과 복구 기간은 정책 승인 전까지 미정이다. 보관본은 계정 소유자의 별도 데이터다. 계정 삭제 시 진행 중 작업 취소, 결과 파일 삭제, 사본 정리와 기존 방 멤버·핀 FK 처리를 함께 검증한다. 팀 메모가 개인 사본에 포함된다는 사실을 사전 고지한다. 보관 기간·회원 탈퇴 처리와 파일 삭제 정책 승인 전 운영 배포하지 않는다.

**조회** — summary는 전체 기간, days는 날짜 오름차순 최대 7일, stops는 position 순, legs는 출발 순이다. 플랜·일자와 전체 요약, 대상 방문·장소·메모, 대상 구간을 일괄 조회한다. 300방문 한도에서 먼저 측정한다. 검토·보관본은 같은 Review 구조를 사용하고 화면용 별도 그래프 테이블을 두지 않는다.

## 3. FE 호출 규약

세션 쿠키 `__Host-onmaru-session`을 포함한다. 변경 시 기존 GET `/auth/csrf`의 token을 X-CSRF-TOKEN에 보내고 CSRF 쿠키와 허용 Origin 검사를 통과해야 한다. 모든 비공개 응답은 no-store다. 아래 신규 경로는 `/api/v1` 기준이며 성공은 `{schemaVersion:"1.2",data:…}`, 실패는 `{schemaVersion,code,message,requestId,details}`다. 기존 방 응답에는 data 래퍼를 추가하지 않는다. ID는 UUID, 버전은 JS 안전 정수, 날짜는 YYYY-MM-DD, 감사 시각은 UTC ISO 8601, 시각은 서울 자정부터의 정수 분이다.

| 화면과 operationId | 경로 | 동작 |
|---|---|---|
| S01 createPlan / findRoomPlan | POST / GET `/map-rooms/{roomId}/trip-plans` | 생성 시 opId와 제목·기간·시간대. 201 PlanRef, 같은 키는 최초 영수증 재생. 다른 키로 중복 생성 시 409 PLAN_EXISTS 후 GET. 조회 결과 없으면 404 PLAN_NOT_FOUND |
| S01S/A readPlan | GET `/trip-plans/{planId}` | limit 기본 7. 처음에는 anchorDayId가 포함된 여행 주부터 읽는다. cursor와 anchor는 배타적. cursor에 planId·revision·다음 날짜를 고정하고 타 계획 혼용 거절. 변경 시 409 PAGE_STALE 후 보던 날짜 기준으로 다시 요청 |
| S02~10, S17~18, S26~30, S36~39, S44~50 editPlan | POST `/trip-plans/{planId}/commands` | 1~30건 순차 검증, 전체 성공 200 Receipt 또는 전체 롤백. opId 하나, 변경당 revision 한 번. 응답은 변경 날짜와 clientId→stopId 대응이다. 최신 행은 readPlan으로 가져온다 |
| S26·S36·S49 previewPlan | POST `/trip-plans/{planId}/preview` | 방문·구간 명령을 적용한 예상 시각과 합계. 저장 없음. 8.4절 참고 |
| S35 listChanges | GET `/trip-plans/{planId}/changes?after=41&limit=50` | after 초과, revision 오름차순, limit 기본 50·최대 100. throughRevision은 마지막 반환값 또는 after. hasMore면 이어 읽는다. 미래 값·이력 공백은 409 RESYNC_REQUIRED. 메모 본문이나 복원용 diff는 제공하지 않는다 |
| S33~34 listLeases | GET `/trip-plans/{planId}/leases` | 활성 임대와 서버 시각. 토큰은 반환하지 않는다 |
| acquireLease / renewLease / releaseLease | POST / PUT / DELETE `/trip-plans/{planId}/stops/{stopId}/lease` | 선점·갱신은 sessionId와 클라이언트가 새 편집마다 생성한 무작위 leaseId를 본문에 넣는다. 해제는 X-Plan-Session, X-Plan-Lease 헤더로 전송, 성공 204 |
| S46 saveMemo | PUT `/trip-plans/{planId}/stops/{stopId}/memo` | 임대 증명, expectedMemoVersion, opId, text. 공백 삭제 의도는 null로 보낸다. 일반 텍스트 240자. 성공 200 Receipt |
| S21~24 reviewPlan | GET `/trip-plans/{planId}/review?revision=42` | 지정 revision과 현재가 같을 때만 전체 일정과 합계를 반환한다. 한 주만 보고 저장해도 여행 전체 대상이다 |
| S25 saveExport | POST `/map-rooms/{roomId}/trip-plan-exports` | 최초 replaceExportId와 expectedExportVersion은 둘 다 null. 교체는 둘 다 필수. 검토한 expectedRevision만 허용. 성공 200 ExportRef |
| S40 listMyPlans | GET `/me/trip-plans` | 참여 중인 원본. 목록 기본 20·최대 50, updatedAt·planId 내림차순 커서, 각 항목의 roomId·planId로 재입장 |
| S40 listExports / getExport | GET `/me/trip-plan-exports` 및 `/{exportId}` | 목록 기본 20·최대 50, updated_at과 id 내림차순 커서. 상세 version 생략 시 최신. 사본 ID와 소유자를 함께 검사 |
| S41~43 requestDiary / getDiary | POST `/me/trip-plan-exports/{exportId}/diaries`, GET `/me/diary-jobs/{jobId}` | 후속. 버전과 opId로 202, 조회는 200. 완료 시 4장. 생성 실패와 재열람은 차감 없음 |

### 편집 명령의 의미

`baseRevision`은 FE가 읽은 버전이다. 미래 값은 거절하고, 과거 값은 관련 버전이 모두 일치할 때만 허용한다. expectedMetaVersion은 모든 명령에서 검사한다. expectedDayVersions에는 원본과 목적지를 포함한 기존 영향 날짜를 한 번씩 넣는다. 메타 명령은 단독으로 보내고, 날짜 축소로 삭제할 날의 버전도 포함한다. 요청 내부의 각 버전 비교 기준은 시작 시점이며 변경은 배열 순서로 계산한다. 같은 방문을 한 배치에서 두 번 수정하지 않는다.

| type | 필드와 검증 |
|---|---|
| addVisit | 새 clientId, place, toDayId, anchor, 양쪽 구간, 체류·시작·비용·메모. place는 placeId 또는 custom 중 하나. 다건 추가는 앞서 만든 clientId를 이후 anchor에서만 참조 가능. 기존 stopId와 clientId 충돌 금지 |
| moveVisit | stopId와 expectedStopVersion, fromDayId·toDayId, 원래 자리 bridgeLeg, 새 자리 양쪽 구간과 fixedStartMin. 같은 날은 자기 자신을 제거한 뒤 이웃을 해석한다. 다른 날 이동도 ID·메모·지출 유지 |
| removeVisit | 원본 일자, 방문과 버전, 남은 앞뒤를 연결할 bridgeLeg. 마지막 방문을 빼면 일자만 남는다. 확정 삭제 후 같은 ID 부활 금지 |
| updateVisit | 체류·고정 시작·비용 전부 제출. custom 생략은 유지, 직접 입력 방문에서만 수정 가능. 재방문에 영향을 주지 않는다 |
| updateLeg | 해당 날짜에서 실제로 인접한 fromStopId·toStopId와 수단·분. 역방향·다른 날 불가 |
| rename / setPalette | 제목은 NFC·앞뒤 공백 제거 후 1~30 사용자 인식 문자. 7개 색상 슬롯은 여행 첫날부터 순환한다 |
| shiftRange | 여행 시작일만 변경하고 방문 순서와 일자 ID를 보존한다. 8.3절 참고 |
| resizeRange | 전체 baseRevision 일치 필수. 기간 밖의 비어 있지 않은 날짜 ID 집합과 confirmedRemovedDayIds가 정확히 일치할 때만 삭제한다. 보존할 방문은 먼저 이동하고 최신 버전으로 재시도한다 |

**이웃과 시간** — anchor의 afterStopId는 직전, beforeStopId는 직후다. 두 값 모두 null은 비어 있는 날이다. 없는 이웃의 구간은 null, 존재하는 이웃의 구간은 mode를 포함한 객체다. 원래 앞뒤가 모두 남을 때만 bridgeLeg를 보낸다. travelMin이 null이면 미확인이고 0은 확인한 0분이다. 좌표가 없을 때도 수동 시간은 허용한다. 첫 방문은 고정 시각 또는 10:00 기본값으로 계산한다. 기존 첫 시각 유지가 필요하면 FE가 새 첫 방문의 fixedStartMin에 명시한다.

같은 날은 기존 시작 슬롯을 우선 유지한다. 시간 고정 방문을 자동으로 덮지 않는다. 이동 전후 첫 방문이 바뀌는 경우 원래 첫 방문에 사용자가 지정한 고정 시각이 있다면 해제 동의를 받아 별도 수정 후 재정렬한다. 다른 날에 자동 배치하는 경우 직전 종료 + 확인된 이동으로 계산한다. 일정 뒤쪽의 다음 고정 시각까지 남는 시간은 대기다. 도착이 고정 시각보다 늦거나 종료가 1440을 넘으면 422로 변경을 보류한다. 이동 미정 뒤에는 다음 고정 시작까지 계산 시각과 총 대기를 null로 둔다. 위치 미정과 미확인은 저장 가능하되 검토에서 누락을 표시한다. 비용 null은 통계 분모에서 빼고 0원은 입력으로 센다.

### C1~C3를 FE에서 재현하기

[examples.json](planner-draft/examples.json)에서 C1은 revision 41, 첫날 v7, 둘째 날 v3, 한옥마을 v2를 전제로 한다. 둘째 날 남부시장 뒤에 도보 10분을 붙인다. 응답은 42와 두 날짜 ID다. 재조회 후 첫날 v8·100분, 둘째 날 v4·170분, 한옥마을 v3·650~710분(10:50~11:50)이 맞아야 한다.

C2는 같은 시작 상태에서 서연이 남부시장을 20분 늘려 먼저 42를 확정한다. 지민의 이동은 409 DAY_VERSION_CONFLICT다. 현재 날짜를 다시 읽어 11:10 도착·12:10 종료를 보여 주고 사용자가 승인하면 새 opId로 43을 확정한다. C3은 C1 응답만 유실된 상황으로 동일 본문을 보내 기존 42 영수증을 받는다. 예시의 C1과 C2는 독립된 세계다. OpenAPI의 개별 예시는 하나의 순차 세션으로 합치지 않는다.

## 4. 멱등성·정합성·연결 복구

### 4.1 쓰기 단위와 잠금

기본 선택은 단일 Spring 인스턴스와 PostgreSQL READ COMMITTED다. 플랜당 최대 20명, 300방문 제안 범위에서 방 행 하나를 짧게 잠그는 비용을 먼저 측정한다. 독립 날짜도 같은 방에서 커밋은 직렬화하되 오래된 요청을 거절할 때는 관련된 버전만 비교한다. 편집 중 사용자 입력을 기다리는 동안 DB 잠금을 잡지 않는다.

1. 세션·Origin·CSRF와 정적 입력을 검증한다. HTTP와 DB 사이에 하나의 Spring 관리 트랜잭션을 사용하고 JdbcTemplate 등 같은 연결에 참여하는 저장소를 쓴다. 외부 호출과 소켓 송신은 잠금 밖에서 한다.
2. planId로 방을 찾고 `map_rooms FOR UPDATE` → 멤버십 → trip_plans → 영향 dayId 오름차순 → stopId 오름차순 → 임대 → 보관본 순으로 잠근다. 방과 플랜의 대응, 활성 회원, 역할, 종료·만료를 재검증한다. 가입·철회·만료 처리도 방 잠금 선행. 기존 actor 모니터와 DB 잠금의 역순 획득을 금지한다.
3. **버전과 임대 검사 전에 영수증을 찾는다.** 생성은 잠근 방의 유일 플랜에서 확인한다. 동일 (planId,opId), actor, 요청 지문이면 이미 확정된 data를 그대로 돌려준다. 다른 본문·사용자는 409 OP_CONFLICT다. 지문에는 명령 종류·경로 ID·정규화한 업무 필드·버전을 포함하고 배열 순서는 유지한다. CSRF·세션·임대 증명은 제외한다. opId는 사용자 동작 한 건마다 새 UUID를 만들고 전송 재시도에서만 재사용한다.
4. 버전, 이웃, 중복, 임대를 확인한다. 영향 구간을 제거하고 순서를 바꾼 뒤 새 구간을 만든다. 목록과 시간표를 다시 계산하고 제약을 확인한다. 삭제·이동으로 다른 사람이 임대한 방문 시각이 변하면 전부 거절한다. 서버는 요청에 빠진 영향 날짜를 검출한다.
5. 목록·시간·비용·날짜가 바뀌는 일자마다 dayVersion을 한 번 올린다. 위치·내용·소속이 바뀐 방문은 stopVersion, 제목·기간·색 변경은 metaVersion, 메모 단독 변경은 memoVersion과 planRevision만 올린다. 생성 시 버전은 1, 비어 있는 메모는 0이다. 모든 성공 편집은 planRevision을 정확히 1 올리고 그 번호로 trip_events와 receipt를 한 번에 기록한다. 실질 변경이 없는 신규 요청은 422 NO_CHANGE다. 생성 이벤트는 revision 1이다.
6. 커밋 오류는 영수증까지 롤백한다. 교착이나 일시 잠금 실패는 서버에서 같은 opId로 최대 1회 재시도하고 계속 실패하면 503이다. FE는 타임아웃·5xx 때 먼저 같은 본문을 재전송한다. 뒤늦은 성공으로 현재 화면 버전을 낮추지 않는다.

**보관 예외** — 인증된 ownerId와 opId로 보관 영수증을 먼저 검사한다. 원본 접근 종료 후에도 본인의 이전 성공만 재생한다. 요청 지문에 roomId와 planId도 포함한다. 신규 저장은 방 잠금 후 재검사하고 검토한 planRevision과 교체 대상 버전을 확인한다. 핀·초대만 바뀌어도 재확인이 뜨던 expectedSeq 조건을 제거한다. 동일 원본 revision을 이미 보관했다면 최초 저장 재시도는 기존 버전을 반환하고 영수증만 추가한다. 과거 사본을 지정한 교체 요청은 409 EXPORT_VERSION_CONFLICT다. 최초 사본은 버전 1, 교체는 1 증가. 동시 최초 INSERT 경합은 유일 위반 후 롤백하고 소유자와 지문을 다시 확인한다. 전체 스냅샷·현재 포인터·영수증은 단일 커밋이다.

**조회 일관성** — 페이지·검토는 읽기 전용 REPEATABLE READ에서 처음 읽은 revision과 목록·집계를 함께 반환한다. 요청 사이에 DB 트랜잭션을 유지하지 않는다. 저장 시 서버가 승인된 버전으로 다시 조립한다. 초안 영수증은 초안 수명, 보관 영수증은 보관본 수명 동안 유지한다. 종료 후 초안 명령은 재생하지 않는다. 방·초대 발급 POST에는 이 규칙을 소급 적용하지 않는다.

### 4.2 편집 임대

- 드래그는 임대를 미리 잡지 않는다. 날짜 이동·삭제는 버전과 기존 임대 유무를 확인한다. 방문 상세 저장(updateVisit)과 메모는 본인의 유효 임대가 필수다. 다른 작업으로 내가 잠근 방문이 바뀌는 경우에도 leaseProofs에 증명을 넣는다. 제3자가 소유한 임대는 거절한다.
- sessionId는 PLAN_READY로 본인에게만 보낸 map_room_sessions.id다. 현재 로그인과 연결된 소켓, 방, 회원, disconnected_at, 만료를 매번 대조한다. leaseId는 소유자 탭 메모리에만 두는 새 UUID다. 단독으로 편집 권한을 부여하지 않는다. 플래너 임대는 서버 시각 + 30초로 설정한다.
- 같은 유효 임대의 POST 재시도는 기존 만료 시각을 반환한다. PUT은 10초마다 같은 쌍으로 현재 시각부터 연장한다. 만료 후 PUT으로 되살릴 수 없다. 명시적으로 새로 선점할 때 leaseId를 교체한다. DELETE는 쌍이 맞을 때만 제거하고 이미 없으면 204다. 다른 임대라면 409다. 편집 종료 시 FE가 해제하고 끊김 시 서버가 회수한다. 유실되면 TTL로 해제한다.
- 권한 상실은 즉시 구독 차단, 만료는 쓰기 차단이다. 연결이 끊기면 초안을 보존하고 재접속·재선점·최신 버전 비교를 거친다. 변경된 본문을 자동 덮어쓰지 않는다. 임대의 선점·반환은 일정 revision을 올리지 않는다.

### 4.3 WebSocket 사용 결정

**일정 편집은 REST 한 경로, 알림은 기존 방 WS 한 연결**로 정한다. 양방향 커서와 멤버 상태가 이미 있어 SSE를 추가할 필요가 없다. 기존 PIN_ADD·PIN_REMOVE는 유지하되 일정 변경을 핀 이벤트로 변환하지 않는다. 플래너에 두 번째 WS나 주기적인 지도 REST 폴링을 추가하지 않는다.

1. 기존 `/api/v1/map-rooms/{roomId}/ws`에 `?planner=1` opt-in을 제안한다. 서버의 Origin·로그인·멤버십 검사를 유지한다. 플래너 연결은 최초 및 재접속 때 lastSeq를 생략해 플래너용 WELCOME을 받고 추가로 PLAN_READY를 받는다. 기존 클라이언트는 확장 메시지를 받지 않는다. 기존 서버가 옵션을 무시하고 5초 안에 READY가 없으면 공유 편집을 읽기 전용으로 전환하고 재연결을 제공한다.
2. 이벤트 수신기를 먼저 등록하고 읽기 중 알림을 버퍼링한다. READY의 planId가 null이면 revision 0, 최초 생성 후 변경 알림으로 조회한다. WELCOME.lastSeq는 방 기준이고 planRevision은 일정 기준이다. 서로 대소 비교하지 않는다.
3. PLAN_CHANGED는 커밋된 변경의 무효화 신호다. 자기 opId면 낙관적 UI를 확정 대기로 표시하되 생성 ID 대응은 HTTP 영수증에서 받는다. 이벤트 수신만으로 적용 완료 revision을 올리지 않는다. 예를 들어 41을 보고 43을 받으면 changes?after=41을 읽어 42~43의 날짜를 모두 무효화한다. 현재 화면을 다시 읽고 미조회 주는 재방문 때 갱신한다. 연속 이력을 못 받으면 전체 요약과 현재 주를 새로 읽는다.
4. PLAN_HEAD는 25초마다 현재 revision과 서버 시각을 전달해 마지막 알림 유실을 찾는다. PLAN_LEASES_CHANGED는 목록 재조회 신호다. 임대는 만료 시각과 탭 복귀 때도 재검사한다. Ping/Pong 25초·60초 타임아웃과 로그인 만료 재검사를 구현 조건으로 둔다. HEAD와 ping은 다른 메시지다.
5. `4010 ROOM_CLOSED`는 재접속 종료, `4000 SUPERSEDED`는 이전 탭 자동 재연결 금지, `4029 SLOW_CONSUMER`와 네트워크 단절은 지터를 섞어 1·2·4·8·16·최대 30초 간격으로 재접속한다. 로그인 만료는 재인증한다. 같은 방의 네 번째 탭이 첫 탭과 서로 끊는 루프를 막는다.
6. 단일 인스턴스에서 미발행 이벤트를 planId별 revision 오름차순으로 한 발행자가 읽는다. DB 커밋 후 소켓 큐에 넘기고 published_at을 기록한다. 실패 시 attempts와 next_attempt_at을 갱신하고 앞선 실패를 건너뛰지 않는다. 별도 워커 확장 전까지 중복 발행을 허용하고 FE가 제거한다. published_at은 수신 확인이 아니다. 접속자 0명일 때도 이력은 남기고 전달 처리를 종료한다. 느린 연결은 커서를 먼저 합치고 필요 시 종료한다. [현재 레지스트리](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabSessionRegistry.java)의 80ms 커서 병합을 재사용한다.

### 4.4 오류별 FE 행동

| HTTP / code | 화면·재시도 |
|---|---|
| 400 VALIDATION_ERROR, 422 INVALID_SCHEDULE / INVALID_ANCHOR / PLAN_LIMIT / NO_CHANGE | details.field, dayIds, stopId로 입력 위치 표시. 수정 전 반복 금지 |
| 401 UNAUTHORIZED, 403 CSRF_INVALID / FORBIDDEN | 재로그인 또는 CSRF 갱신. 권한 회수 시 캐시와 구독 정리 |
| 404 PLAN_NOT_FOUND / STOP_NOT_FOUND / EXPORT_NOT_FOUND | 원본 삭제·접근 불가. 타인 사본 존재를 노출하지 않는다. 방문이 사라지면 날짜로 초점 복귀 |
| 409 DAY_VERSION_CONFLICT / STOP_VERSION_CONFLICT / META_VERSION_CONFLICT / MEMO_VERSION_CONFLICT | 최신 버전과 사용자 입력을 함께 보여 주고 재승인 후 새 opId |
| 409 LEASE_HELD / LEASE_EXPIRED | 담당자·만료 표시 또는 재선점. 다른 세션 증명 재사용 금지 |
| 409 REVISION_CONFLICT / EXPORT_VERSION_CONFLICT / PAGE_STALE / RESYNC_REQUIRED | 검토·해당 페이지를 새로 읽고 바뀐 날을 강조한다 |
| 409 OP_CONFLICT / PLAN_EXISTS | 키 재사용은 요청 버그로 기록한다. 중복 생성일 때만 기존 방의 플랜을 조회한다 |
| 410 ROOM_CLOSED / ROOM_EXPIRED | 쓰기와 자동 재시도 중단. 개인 보관본이 있으면 열기 |
| 429 RATE_LIMITED / DIARY_QUOTA_EXCEEDED | 대기 가능하면 details.retryAfterSeconds 사용. 월 한도는 다음 KST 월 안내 |
| 500 / 503 | 확정 여부 불명. GET 재조회 또는 멱등 쓰기만 같은 키로 재전송. 초대 발급·방 생성은 자동 반복 금지 |

### 4.5 탐색과 AI 경계

- [FE 추적표](../../specs/traceability/fe-be-traceability-matrix.md)의 MAP-F001/004는 [map-info](../../contracts/openapi/map-info.openapi.yaml) 목록·상세와 대조한다. `/api/v1/map/info/places`의 bbox와 cursor는 이름 검색 기능이 아니다. 현 단계 한옥 검색은 불러온 한옥 범위임을 표시한다. 일반 식당·숙소는 직접 입력하고 주소 변환 실패를 이유로 이름 저장을 막지 않는다.
- MAP-F002는 [실제 controller](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/insights/InsightsController.java)의 GET `/api/map/heat?lat=&lng=&level=&radius=`를 사용한다. 시군구 관측값과 no-store를 유지한다. 장소 단위 실시간 대기시간을 만들지 않는다. 데이터 부족·조회 실패·표시 끄기를 구분한다.
- [Journey OpenAPI](../../contracts/openapi/journey.openapi.yaml)의 탐색 실행과 개인 대화는 기존 계약을 따른다. 선택한 장소만 addVisit으로 변환한다. 탐색 문맥을 요구하는 saved-journeys와 수기 여행 보관은 분리한다. FastAPI나 외부 모델이 DB에 일정을 직접 쓰지 않는다.
- 일기 요청은 소유자와 보관 버전을 먼저 검사하고 KST 월 행을 생성·잠근 뒤 회원별 opId를 재확인한다. 동일 요청은 기존 jobId와 현재 상태, 다른 본문은 409다. 최초 요청만 잔여량을 예약하고 커밋 후 실행한다. worker는 세대·상태 조건으로 단 한 번 성공 전이하며 reserved를 used로 이동한다. 실패·만료는 예약만 반환한다. 월 경계에서도 원 예약 월을 정산한다. 부분 이미지 실패·늦은 성공·재조회는 추가 차감하지 않는다. 대화·팀 메모·위치 원문은 생성 입력에서 제외한다.

## 5. 성능 가설과 포트폴리오 증거

**측정 전 목표**다. 도구 후보는 PostgreSQL Testcontainers, Spring 통합 테스트, k6, Micrometer와 개발 DB의 EXPLAIN (ANALYZE, BUFFERS)다. 운영 사용자 데이터는 쓰지 않는다.

| 실험 | 비교할 구현과 조건 | 판정 기준 |
|---|---|---|
| B1 주간 조회 | 날짜·방문별 추가 조회와 일괄 조회 비교. 메타·일자 → 방문과 장소 → 구간 → 메모 유무·임대를 묶어 조회. 같은 7일에 14·70·300방문 | 인증 쿼리 별도, 본문 SQL ≤ 5회 목표. 행 중복·전송량·p50/p95/p99·실행 계획 비교. 조인 한 번의 행 폭증도 확인 |
| B2 충돌 비용 | 같은 플랜 2·10·20명과 여러 플랜 분산 부하 비교. 루트 잠금 대기와 날짜 재정렬 갱신 행 수 측정 | 정상 이동 p95 ≤ 250ms 제안. 예상 409와 5xx를 분리하고 유실·중복·부분 반영 0건. 대기 병목 확인 후에만 날짜별 잠금과 순번 발급 구간 단축 검토 |
| B3 재접속 | WS 발행 직전·직후 프로세스 중단, 동일 opId 재전송, 역순 수신 | 복구 후 두 화면과 DB의 순서·합계 일치. 정상 연결 전파 p95 ≤ 500ms, 재연결 후 수렴 p95 ≤ 2초 목표. 미발행 최고 대기 시간 기록 |
| B4 저장과 비용 | 동시 보관 20회, 잔여 일기 1회에 서로 다른 20요청, 중복 완료 콜백 | 동일 보관 키에 버전 1개, 일기 성공 최대 1건, 음수·이중 차감·만료 예약 잔류 0건 |
| B5 읽기 캐시 판단 | 우선 일괄 조회와 인덱스로 측정. 반복 검토가 병목일 때만 planId·revision별 집계 캐시 실험 | 권한 재검사 후 집계만 사용. 적중률과 p95, 메모리, 무효화 오류를 함께 비교. no-store 지도 응답과 개인 메모는 제외 |

**재현 절차** — C1과 C2는 각각 초기화한다. C2에서 B가 먼저 커밋하면 sun 버전 4, 11:00 시장 종료다. A의 첫 명령은 충돌하고 재확인하면 11:10~12:10 방문, 둘째 날 총 190분이다. C3은 동일 키 병렬 20회와 다른 본문 재사용, C4는 같은 회원 다른 탭과 임대 만료, C5는 저장 직전 수정과 만료 후 열람, C6은 지도 응답 역순을 확인한다. 추가로 양방향 날짜 이동을 동시에 시작하고, 구간 삭제 직후 강제 실패시켜 원래 일정이 보존되는지 검사한다.

- 같은 DB 크기·CPU·풀 크기·커밋·데이터 시드로 1분 예열, 5분 측정, 3회 반복한다. 읽기 80%, 이동 15%, 메모 5%와 충돌 집중 부하를 분리한다. 처리량·실제 표본 수·오류율을 붙인다. 과부하에서 버려진 요청도 센다.
- 클라이언트 왕복과 서버 처리, DB 잠금 대기, 커밋→발행, 상대 화면 반영을 나눠 기록한다. 테스트 runId와 opId는 비식별 테스트 추적에만 사용하고 운영 지표 라벨은 연산·결과·부하 구간으로 한정한다. 초대 원문·메모·대화·좌표·쿠키·키는 로그에 남기지 않는다.
- 면접 자료는 실패 재현 타임라인, 제약 위반을 막는 테스트, 쿼리 계획 전후, 부하 결과와 기각한 대안 한 가지로 구성한다. 예를 들어 루트 잠금으로 정합성을 얻은 대신 같은 방의 쓰기 지연이 어디까지 늘었는지 밝힌다. 실험 전 개선율을 쓰지 않는다.

## 6. 구현 순서와 승인할 사항

1. **두 사람의 하루** — 동봉한 C1·C2 예제를 FE와 검토하고 오류 봉투와 시간 규칙을 확정한다. Spring에 명령 서비스와 PostgreSQL 제약, FE에 G2 목록과 미리보기를 연결한다. 재방문·위치 미정·긴 여행·동일 시각 충돌을 통과시킨다.
2. **방과 보관** — 임대·WS 복구·변경 기록·보관본을 연결하고 C3~C5를 자동화한다. 모듈 내부부터 시작한다. 오프라인 다중 쓰기 요구가 생기기 전 CRDT나 별도 브로커는 보류한다.
3. **탐색과 기록** — C6, 온이의 개인 추천 가져오기, 내 플랜 일기 순으로 확장한다. 카카오 검색은 통합안 v0.5의 3초·자동 재시도 없음·비저장 규칙을 적용한다. 별도 주소 변환 공급자는 도입 전 서버 키 보관, 전체 5초 예산과 일시적 5xx 1회 재시도, 사용자당 초당 2회, 429 대기, 페이지 상한·중복 제거, 좌표 검증, 오류율·쿼터 관측을 확정한다. 생성 요청은 멱등성이 보장되지 않으면 자동 재호출하지 않는다.
4. **결정 후 정본화** — 방당 초안 수, 한 여행의 방문 상한, 임대 시간, 기간 단축·보관본 삭제, 월 한도와 비용 정책을 승인한다. 실행 Issue별로 FE 추적표·OpenAPI·WS schema·fixtures를 갱신하고, 스키마 변경 PR에 Flyway와 DB 정본을 함께 반영한다. 이번 문서는 설계 제안만 포함한다.

## 7. 검증 기록과 남은 통합 테스트

v0.3에서 PostgreSQL 17 격리 DB에 모델과 check.sql을 다시 적용했다. 임시방의 null 만료, 임시방에 직접 플랜 연결, 플래너에 유한 만료 지정은 거절됐다. 발급 후 72시간 경계의 초대와 90일 뒤 만료 후보 조건을 비교했다. 실제 로그인·퇴장·스위퍼 경합·WS 재접속은 통합 테스트가 필요하다. 아래 경합 실험은 v0.2에서 수행했다.

### 2026-12-23 설계 검증

| 확인한 항목 | 결과와 한계 |
|---|---|
| 격리 PostgreSQL 17.11 | V003의 회원 테이블과 V020 공개 ID, V058 방 DDL을 로드했다. catalog_place_identity는 ID만 있는 대역으로 만들고 마이그레이션 예약 기록은 제외했다. 신규 13개 테이블 92개 열을 조회해 ERD를 생성했다. 전체 Flyway 기동 검증은 남았다 |
| check.sql | 다른 플랜의 직접 장소 참조, 날짜 간 구간, 중복 순번, 불완전 좌표, 61일, 동일 opId, 타인 영수증, 월 한도 초과를 거절했다. 순번 교환, 중복 키 직전 변경 롤백, 방 삭제 뒤 개인 보관본 유지도 확인했다 |
| 동일 키 경합 | pgbench 클라이언트 20개·스레드 4개·각 1회. 20/20 트랜잭션 완료, 실패 0, revision 41→42, 두 dayVersion 7·3→8·4, 이벤트 1행. 아래 최소 SQL은 버전·영수증 경합만 검사한다. 실제 이동, HTTP 재시도 응답, WS 발행이나 성능 목표 달성은 입증하지 않는다 |
| 계약 | OpenAPI 3.1 경로 15개·operation 18개, 내장 요청·응답 예시 25개, C1~C3와 WS 기본 4개·포커스 5쌍을 스키마와 대조했다. Mermaid CLI로 ERD 렌더링 확인 |

재검증은 **운영 데이터가 없는 격리 DB**에서만 한다. 기존 참조 테이블을 준비한 뒤 model.sql과 check.sql을 각각 `psql -v ON_ERROR_STOP=1 -f 파일명`으로 실행한다. check.sql은 자체 롤백한다. 아래 경합 실험은 별도의 빈 DB에 방 하나, 해당 플랜 revision 41, 두 일자 버전 7·3을 준비하고 같은 opId가 없는 상태에서 실행한다. 예시 ID는 examples.json을 따른다. pgbench의 각 클라이언트가 동일 사용자의 동일 요청을 반복하는 조건이다.

```sql
BEGIN;
SELECT id FROM onmaru.map_rooms WHERE id='00000000-0000-4000-8000-000000000002' FOR UPDATE;
WITH advance AS (
 UPDATE onmaru.trip_plans p SET revision=revision+1 WHERE id='00000000-0000-4000-8000-000000000001' AND NOT EXISTS
 (SELECT FROM onmaru.trip_events WHERE plan_id=p.id AND op_id='00000000-0000-4000-8000-000000000009') RETURNING id,revision
), days AS (
 UPDATE onmaru.trip_days SET day_version=day_version+1 WHERE plan_id IN (SELECT id FROM advance) RETURNING id
)
INSERT INTO onmaru.trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
SELECT id,revision,'00000000-0000-4000-8000-000000000009','00000000-0000-4000-8000-000000000005','edit','same',jsonb_build_object('planRevision',revision),ARRAY(SELECT id FROM days),false FROM advance;
COMMIT;
```

### API 구현 후 병합 전 검증표

| 순서 | 재현 조건 | 통과 판정 |
|---|---|---|
| 1 | 방 생성의 첫 저장 직후 오류 주입. 이어 초대·가입·철회·핀 추가·종료 경합 | 불완전 방 0개, 정원 초과 0개, DB 순번과 actor 일치. 기존 v1 클라이언트가 확장 메시지를 받지 않음 |
| 2 | 플랜 생성 응답 유실 뒤 다른 사용자가 수정하고 최초 요청 재시도 | 최초 영수증 재생, 재조회 시 최신 버전. 다른 사용자·본문으로 같은 opId를 전송하면 409 |
| 3 | 한 방문을 반대 방향으로 옮기거나 삭제와 이동을 경합. 두 번째 날짜 쓰기 직후 예외 주입 | 한쪽만 성공 또는 전부 롤백. 남은 방문·메모·비용·연결의 합이 일치. 다른 날짜만 고친 요청은 재승인 없이 성공 가능 |
| 4 | 두 탭 동시 선점, 만료 후 다른 사람이 선점, 이전 탭이 지연 PUT·DELETE 전송 | 예전 탭이 새 임대를 연장하거나 빼앗지 못한다. 삭제된 방문에 대한 메모 재시도로 방문이 복구되지 않는다 |
| 5 | 커밋 직후 서버 재기동, WS 발행 후 표시 전 중단, 마지막 이벤트만 유실 | HEAD·재접속으로 새 버전 발견. 지연된 HTTP 영수증·중복 WS를 합쳐 결과 한 번 표시 |
| 6 | 검토 중 핀만 변경, 이어 메모 변경. 같은 계정이 다른 탭에서 사본 교체 | 핀 변경만으로 재검토하지 않는다. 메모 변경은 409. 동일 사본 버전 동시 교체는 최대 한 번 성공 |
| 7 | 월말 1회 남은 계정에 20개 작업, 1월 생성 2월 완료. 완료와 만료 경합 | 1월에만 한 건 정산. 2월 잔량 영향 없음. 타인 사본이나 작업 ID로 상세 조회 불가 |

FE와 BE는 이 검증표를 공유한다. 기존 [도메인 기본값](domain-rules-and-backend-plan.md) D1·3·4·9는 후보 핀에 남긴다. D2·7·8은 유지한다. D6은 MAP에 한정하고 PLANNER는 1.1절을 따른다. D5·10은 탈퇴와 방 종료 시 구독·임대·사본 정리까지 점검한다. 신규 기능 ID와 계약의 정본 승격은 구현 Issue에서 처리한다.

## 8. 플래너 v0.3에서 합의할 구현 규칙

**하루는 공동 플랜 안의 편집 단위다.** 14일 여행은 방 1개, 플랜 1개, 일자 14개다. 참여자가 날짜를 바꿔도 방을 나가거나 다시 가입하지 않는다. 지도만 보는 기존 사용자에게 일정 데이터를 보내지 않는다. [FE 동작·테스트](journey-planner-fe.md) 6~9절과 함께 검토한다.

### 8.1 기존 서비스와 신규 계약을 나누는 기준

| 기존 동작 | 유지할 경로 | 변경 범위와 배포 순서 |
|---|---|---|
| 지도 협업 | [방·초대·핀·snapshot](../../contracts/openapi/map-collab.openapi.yaml), WELCOME, PRESENCE, CURSOR(S) | 방 직렬화와 접속 판정부터 보강한다. [기존 DTO](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/dto/MapCollabDtos.java)는 invite에 id가 없다. FE의 invite.id와 맞춰 발급 결과에 `id`를 추가하는 별도 호환 변경이 필요하다. 그 전엔 링크 복사만 제공한다 |
| 플랜 편집 | 기존 로그인·멤버십·공개 장소 ID | `trip-plans`를 Spring 내부 모듈로 추가한다. 후보 핀은 1개 장소를 가리키고, 방문은 같은 장소·다른 날·다른 시간에 각각 ID를 가진다. 기존 핀을 자동 이관하거나 양쪽에 동시에 쓰지 않는다 |
| 온이·여정 | [탐색 턴·실행·SSE·saved-journeys](../../contracts/openapi/journey.openapi.yaml) | 개인 탐색과 재개 기능은 유지한다. 추천이 완결되면 FE가 선택한 공개 장소만 방문 명령으로 바꾼다. 개인 대화 ID·프롬프트·취향은 방에 전달하지 않는다. 여러 추천은 화면에서 고른 순서로 한 배치에 담는다 |
| 주소·검색·온기 | MAP-F001~004, 4.5절 | 외부 결과는 열람 전용이며 직접 입력은 독립적으로 시작한다. 별도 주소 변환·전국 검색·실제 길찾기는 공급자와 계약 확정 전 제공 범위를 표시한다 |
| 미리보기·보관 | `previewPlan`, `reviewPlan`, `saveExport` | 편집 직전 영향, 여행 전체 검토, 개인 버전 기록을 각각 분리한다. 개인 사본으로 새 공동 방 열기는 별도 동의와 메모 복제 정책이 필요해 보류한다 |

구현 순서는 기존 방 회귀 테스트 → DB·REST·알림을 비공개 플래그로 배포 → 두 FE 버전 혼합 검사 → 신규 방 일부 공개 순이다. 구버전은 기존 WS 규약만 사용한다. 문제 시 신규 생성과 편집 플래그를 내리고 기존 방·저장본 읽기를 유지한다. 초안 테이블을 롤백으로 삭제하지 않는다. 추가 명령과 오류 코드는 승인 후 정식 OpenAPI·WS 스키마, Flyway, [DB 정본](../../database/schema.md), [추적표](../../specs/traceability/fe-be-traceability-matrix.md)에 함께 승격한다.

### 8.2 커서·보고 있는 날짜·편집권

[웹·모바일 참여자 화면](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1813)의 ‘지금 3명이 보고 있어요’는 접속 회원 수다. 방 가입자 수, 소켓 수와 다르다. 같은 회원이 세 탭을 열면 한 명으로 세고, 첫 연결과 마지막 종료에서만 PRESENCE 상태를 바꾼다. 재접속의 이전 연결 종료가 새 연결을 지우지 않도록 세션별 제거 후 남은 수를 계산한다.

| 신호 | 송신·수신 | 권위와 수명 |
|---|---|---|
| 지도 포인터 | 기존 `CURSOR` → `CURSORS.payload.cursors[]` | 지도 위 지점의 lat·lng 쌍. 기기 위치·화면 픽셀·줌 값은 보내지 않는다. 개별 회원의 변경분만 병합. null 두 개면 즉시 제거 |
| 일정에서 보는 곳 | 신규 `PLAN_FOCUS` → `PLAN_FOCUS_CHANGED` | 서버가 인증된 memberId를 채운다. DAY·MAP은 dayId, VISIT·DRAG는 dayId와 stopId, CLEAR는 둘 다 null. 일자와 방문이 같은 활성 플랜에 속하는지 확인한다 |
| 실제 편집 | 임대 API → `PLAN_LEASES_CHANGED` → 목록 재조회 | 편집 차단의 근거는 유효 임대와 서버 검사다. 포커스와 드래그만으로 잠그지 않는다 |
| 저장된 변경 | `editPlan` 또는 `saveMemo` → `PLAN_CHANGED` | 확정 후 DB 기록. 원격 화면은 관련된 주만 다시 받아 갱신한다 |

**커서 처리 순서**

1. 기존 [handler](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabWebSocketHandler.java)는 숫자가 아닌 값을 null로 바꿀 수 있다. 파싱 전에 숫자 두 개 또는 명시적 null 두 개만 받는다. 위·경도 범위와 유한성도 검사한다. 형식 오류는 기존 ERROR/VALIDATION_ERROR로 처리한다. 위치를 로그로 남기지 않는다.
2. 지도는 FE 10Hz, 방어 상한은 기존 회원당 20Hz다. [registry](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabSessionRegistry.java)의 80ms 병합은 유지한다. 현재 순회 후 clear 사이 새 좌표가 지워질 수 있다. 방마다 짧은 잠금 안에서 최신값 맵을 교체한 뒤 이전 맵만 전송한다. 송신은 잠금 밖 단일 세션 큐로 직렬화한다. 4KB를 넘는 묶음은 회원 경계에서 나눠 보낸다. 유실 가능한 커서 때문에 편집 응답이나 변경 알림을 버리지 않는다.
3. `?planner=1` + PLAN_READY 연결만 새 포커스 메시지를 송수신한다. 수신자에게 sessionId·leaseId를 노출하지 않는다. 회원당 포커스 초당 최대 5회 제안. day/stop 소속은 커밋 후 갱신하는 방 내 ID 집합으로 확인하고 캐시가 준비되지 않았으면 신호를 생략한다. 오래된 ID는 버린다. 10Hz 커서마다 DB를 조회하지 않는다.
4. 지도와 포커스는 각각 마지막 실제 입력 세션을 기억한다. 같은 회원 다른 탭에서 실제 입력이 오면 소유자가 바뀐다. 이전 탭의 종료·CLEAR로 새 탭의 위치를 지우지 않는다. 포커스는 탭이 보이고 활성일 때만 동일 값 5초 간격 갱신을 허용한다. 실제 입력은 refresh=false, 동일 값 유지 신호는 refresh=true다. 서버는 소유 세션·대상 일치·유효 기간 안에서만 갱신하고, CLEAR 갱신이나 소유권을 잃은 탭의 갱신은 버린다. 커서는 마지막 수신 3초, 포커스는 15초가 지나면 숨긴다. 연결 교체·로그아웃 시 폐기한다. 늦은 포커스가 이동 전 dayId를 가리키면 표시하지 않는다.
5. 두 신호 모두 메모리에만 두며 opId, roomSeq, planRevision, 이력, 개인 보관본을 만들지 않는다. 신규 접속자는 다음 입력까지 기본 접속 상태를 본다. 지도 좌표와 포커스를 결합해 타인이 정확히 어느 방문을 보는지 추측하지 않는다.

### 8.3 날짜와 편집 명령의 경계

| 사용자 의도 | 명령과 서버 처리 | 경합·실패 |
|---|---|---|
| 다른 날 보기 | `readPlan?anchorDayId`에 해당하는 GET. 일자는 첫날부터 7개 단위로 묶는다. 첫 로드의 summary로 전체 날짜와 dayId를 안다 | 스크롤·선택은 쓰기 0건. 기간 변경으로 없어진 dayId는 새 summary를 받아 가장 가까운 날짜로 이동 |
| 일정을 통째로 미루기 | OWNER가 단독 `shiftRange(startDate)` 전송. 기존 길이, dayId, 방문, 구간, 시각, 순서를 보존한다. 날짜를 늦출 때 마지막 날부터, 앞당길 때 첫날부터 한 행씩 갱신해 UNIQUE 충돌을 피한다 | 정확한 baseRevision과 metaVersion, expectedDayVersions는 빈 객체. 영향 날짜에 활성 임대가 있으면 409. 모든 dayVersion과 metaVersion을 한 번 올린다 |
| 앞뒤 기간 조정 | OWNER가 단독 `resizeRange` 전송. 달력 날짜의 교집합은 기존 ID를 유지한다. 신규 날짜는 빈 날이다. 제거되는 모든 일자의 버전을 검사한다 | 비어 있지 않은 날만 별도 삭제 확인. 활성 임대가 있는 제거는 거절한다. 서로 겹치지 않는 기간은 일정 전체 삭제 가능성을 명시하고 ‘그대로 옮기기’를 먼저 제안한다 |
| 하루에 더 넣기 | 빈 날은 양쪽 anchor·구간 모두 null. 당일 마지막에 넣으면 after만 지정. 중간 삽입 시 기존 직행 구간을 제거하고 새 두 구간을 받는다 | 동시에 같은 빈 날에 추가하면 먼저 확정된 방문 뒤에 넣을지 재확인한다. 서로 다른 날의 독립 작업은 관련 버전이 맞으면 둘 다 성공한다 |
| 당일 순서 변경 | 첫 방문 두 곳이 각 40분이면 10:00과 11:00 슬롯을 유지한다. 원본 구간 제거 후 새 인접 쌍을 만든다 | 체류가 달라지거나 새 구간이 미정이면 시각 변동을 미리 보여 준다. 암묵적 고정 시각을 생성하지 않는다. 고정 시각 변경 동의 전까지 제출 금지 |
| 날짜 사이 이동 | 출발·도착 양쪽 버전과 이동 방문 버전을 검사한다. 방문 ID, 지출, 메모를 유지하고 양쪽 합계와 새 경로를 한 번에 확정한다 | 한쪽만 유효해도 부분 반영하지 않는다. 양방향 교차 이동은 같은 dayId 잠금 순서로 실행한다 |

`resizeRange`는 새 날짜와 제거 날짜를 모두 changedDayIds에 담는다. 각 60일이 완전히 다르면 합집합이 **120개**다. HTTP 영수증·changes·WS 스키마를 함께 수정했다. 이 경우 WS 4KB 한도를 넘으면 해당 연결에 작은 PLAN_HEAD만 보내고 HTTP changes로 복구한다. 메타 변경은 항상 전체 summary와 주 경계를 다시 계산한다. 방문·메모 편집이 다른 주의 정보까지 덮지 않도록 읽은 revision을 주별로 기록한다.

### 8.4 미리보기에서 확정까지

1. 사용자가 놓을 위치를 정한 뒤 `POST /api/v1/trip-plans/{planId}/preview`에 방문·구간 Command를 보낸다. 드래그 중 매 프레임 전송하지 않는다. 미리보기는 읽기 전용 일관 스냅샷에서 권한, 임대, 버전과 시간 계산을 실제 명령과 같은 함수로 검사한다. 행 잠금·영수증·이벤트·버전 증가가 없다.
2. 응답은 `atRevision`과 영향 날짜별 방문 시각·합계다. visitKey는 기존 stopId 또는 추가 중 clientId다. 변경 전후 차이를 표시한다. 409는 최신 날짜를 재조회하고 422는 입력을 유지한다. 응답을 예약이나 잠금으로 취급하지 않는다.
3. 동일 내용으로 확정하면 같은 opId의 원래 Command를 `/commands`로 전송한다. 서버가 다시 검사한다. 미리보기 이후 관련 값이 바뀌었으면 409로 돌아온다. 새 의도는 새 opId다. 응답 유실 시에는 미리보기를 다시 하지 않고 확정 요청을 그대로 재시도한다.
4. 메모 쓰기는 memoVersion과 planRevision만 증가시킨다. affected dayId를 changedDayIds에 반드시 넣고 해당 주의 상세와 검토를 무효화한다. dayVersion만으로 캐시가 최신이라고 판단하지 않는다. 적용 완료를 저장할 때는 메모를 포함한 전체 planRevision을 확인한다.

### 8.5 화면과 계약이 어긋나는 지점

- **S35 변경 기록과 복원**. 최근 20건은 현재 revision R에서 `after=max(0,R-20)`로 읽고 R까지만 역순 표시한다. 다음 페이지는 가장 오래된 번호 직전까지 같은 방식으로 읽는다. P0는 작성자·시간·종류·날짜만 보여 준다. [복원 시안](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1615)의 최초 추천 원본은 trip_events로 복구할 수 없다. P1 별도 승인 후 추천 채택 시점의 `(plan_id,day_id,source_revision,schema_version,snapshot)` 기준본을 방 수명 동안 보관한다. 복원 전 추가·삭제·메모 유실을 비교하고 OWNER 재확인, 임대 검사, 최신 버전 확인 후 새 변경으로 기록한다. 다른 날로 이동한 방문은 자동 복제하지 않는다. 기준본 없는 날은 복원 불가. 이번 18개 API에서 복원은 제외한다.
- **S40~43 보관과 일기**. Stop.thumbnailUrl과 목록 coverUrl은 공개 이미지 없으면 null, 표지는 날짜·순서상 첫 유효 이미지다. 서명 URL 자체를 영속화하지 않는다. 목록은 현 버전의 성공한 일기 우선, 없으면 최근 작업의 jobId·state와 계정 단위 diaryRemaining을 한 번에 제공한다. 기능 비활성은 null, 0은 소진이다. 작업 중복을 막기 위해 보관 버전을 잠근 뒤 동일 버전의 진행·성공 작업이 있으면 기존 작업을 열고 새 차감을 금지한다. 재생성이 필요하면 별도 정책을 합의한다. 성공은 네 장에 각 500~900자, 그 외 result는 null이다.
- **S01C 당일 알림**. 저장한 일정의 서울 날짜와 시각이 확정된 방문만 화면에 보여 준다. 실제 방문을 판정하지 않는다. 푸시 동의·기기 등록·변경 및 취소 시 예약 폐기 계약이 생기기 전 ‘10분 전 알림’은 노출하지 않는다.
- **S39 실행 취소**. 이동은 최신 이웃과 버전에 대한 역방향 이동이다. 삭제 취소는 원본 장소·체류·비용·메모를 명시해 새 방문으로 추가한다. 삭제된 ID를 부활시키지 않는다. 현재 권한과 이웃이 맞지 않으면 자동 삽입을 중단한다.

- **S03·S03B 직접 장소**. 현재 Custom은 이름·유형·좌표만 영속화한다. 이전 PRD의 독립적인 주소 메모, 태그, 임의 대표 이미지 변경은 이번 계약에 없다. 유형별 기본 이미지를 쓰고 주소 입력은 위치 탐색용으로 표시한다. 별도 보존이 필요하면 공동 공개 범위와 길이를 정한 뒤 DB와 DTO를 같이 확장한다. 숙소의 체크인과 다음 날 출발은 별개 방문으로 두고 밤 시간을 이동으로 더하지 않는다.

### 8.6 재현 방법

[검증 스크립트](planner-draft/verify.py)는 PyYAML, jsonschema, openapi-spec-validator가 있는 Python 환경에서 `python3 docs/planning/map-collab/planner-draft/verify.py`로 실행한다. [예시](planner-draft/examples.json)의 C1.before와 C1.after는 동일한 2일 여행의 41·42 버전이다. placeId와 좌표는 목업 전용이다. shift와 resize는 같은 시작 상태에서 각각 실행하고 emptyDay는 빈 3일차가 있는 별도 상태에서 시작한다. OpenAPI 예시는 호출별 독립 예시다. 이 검사는 스키마와 샘플의 연속성을 확인한다. 서버 원자성, WS 전달, 기기 렌더링은 실서비스 코드에서 별도로 측정한다.

<a id="viewport-be"></a>

## 9. 지도마루와 플래너가 함께 쓰는 공간 조회

**먼저 FE에서 한 번의 지도 이동이 여러 조회로 번지는 문제를 해결한다.** 이후 같은 요청을 기존 격자, 고정 사각 격자, H3에 각각 넣어본다. 새 집계기 채택은 검증 뒤에 결정한다. 이번 제안은 지도 정보 조회 내부의 변경 후보로, 플래너 18개 API나 운영 DB를 바꾸지 않는다. [FE 동작과 C17~C22](journey-planner-fe.md#viewport-fe)로 함께 검증한다.

### 9.1 조회와 공동 편집의 경계

| 사용자가 하는 일 | 데이터 기준과 처리 |
|---|---|
| 지도 도구에서 주변 장소 열기 | [MAP-F001·004](../../specs/traceability/fe-be-traceability-matrix.md)의 장소 탐색을 [지도 정보 v1](../../contracts/openapi/map-info.openapi.yaml)의 `getMapInfoViewport`로 연결한다. 공개 카탈로그의 `snapshotId`로 일관성을 잡는다. |
| 온기 보기 | MAP-F002의 혼잡도는 독립 레이어다. 카탈로그의 장소 수를 방문객 수로 표시하지 않는다. 온기 데이터가 없는 구역은 정보 없음으로 둔다. |
| 동료와 같은 지도를 보기 | 일정은 `planRevision`, 커서는 방 WS에서 관리한다. 커서 좌표를 지도 조회 중심으로 사용하지 않는다. 공개 읽기 캐시에 방 ID, 메모, 예산, 회원별 선택을 넣지 않는다. |
| 지도에서 2일차에 담기 | `PLACE.placeId`는 projection의 `public_id`다. 집계 ID나 DB UUID는 받지 않는다. 현재 공개 장소로 다시 검증하고 `previewPlan` → `editPlan(addVisit)`에서 대상 dayId와 이웃·버전·멱등성 규약을 적용한다. 같은 장소를 다른 날 방문할 때는 별도 stopId를 발급한다. |

예시 요청은 `GET /api/v1/map/info/viewport?bbox=127.13,35.80,127.17,35.83&zoomLevel=6&category=HANOK&language=ko-KR&limit=60`이다. 좌표는 서·남·동·북 순서다. 부분 교차 시 서비스 영역(동경 120~132°, 북위 30~45°)으로 잘라 `servedBbox`를 반환하고, 비교차 또는 잘못된 범위는 400이다. `regionCode`는 선택 조건이다. 아래 만료 처리 합의 후 첫 조회는 최신 공개본, 연속 탐색은 반환된 유효한 `snapshotId`를 지정한다. 409면 한 번만 최신본으로 다시 읽고, 503이면 기존 일정은 유지한다. 공개 조회의 409와 일정 편집의 버전 충돌은 복구 동작이 다르다.

**P0 선행 수정 제안 · 공개본 만료**. OpenAPI에는 409가 있지만 현재 JDBC는 요청 UUID가 활성 공개본과 다르면 IllegalStateException을 던지고 [컨트롤러](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/map/viewport/MapInfoViewportController.java)는 이를 503으로 매핑한다. 반대로 캐시의 snapshotMatches는 명시된 ID와 저장된 ID가 같으면 활성 여부를 다시 보지 않는다. 같은 요청이 캐시 유무에 따라 다른 결과를 낼 수 있다.

1. 형식이 잘못된 UUID는 400이다. 유효한 ID를 지정하면 요청 시작 시 활성 공개본을 확인한다. 활성본이 있는데 요청 ID와 다르면 캐시 적중 여부와 무관하게 409 SNAPSHOT_EXPIRED를 반환한다. 활성본 자체가 없거나 DB 확인 실패·시간 초과이면 503 CATALOG_UNAVAILABLE이다. 이때 오래된 캐시로 409를 덮지 않는다.
2. 확인한 revision을 한 조회 안에서 고정한다. 발행 교체로 해당 데이터를 읽을 수 없게 되면 활성본을 다시 확인해 만료와 장애를 구분한다. 같은 revision임이 확인된 경우에만 이후 집계 장애 시 STALE을 허용한다. 키에 지정된 revision과 실제 응답 revision이 다르면 저장하지 않는다.
3. C21에서 R1 적재 → R2 발행 → R1 명시 요청을 캐시 적중·미스로 각각 실행한다. 둘 다 409, ID를 뺀 후속 조회는 R2, DB 단절은 503이어야 한다. FE에서 snapshotId 전송을 켜기 전 실제 Spring 통합 테스트로 확인한다.

[현행 JDBC](../../../adapters/persistence-jdbc/src/main/java/com/yrootlab/onmaru/persistence/catalog/JdbcMapViewportQueryRepository.java) 기준으로 Kakao 레벨 1~5는 PLACE 우선, 6~7은 CLUSTER, 8~10은 DISTRICT, 11~14는 REGION이다. 개별 장소가 `min(limit,60)`을 넘으면 묶고 행정구역도 상한과 결과에 따라 더 넓은 단위 또는 묶음으로 전환한다. CLUSTER 응답 안에 장소가 하나인 셀은 PLACE로 온다. 화면은 각 `item.type`을 읽는다.

### 9.2 다섯 단계의 변경과 검증

| 단계 | 구현 후보 | 통과 조건 |
|---|---|---|
| 1. 발행 시 공간 키 생성 | [V036](../../../apps/spring-api/src/main/resources/db/migration/baseline/V036__495_map_info_read_projections.sql)의 장소·분류 projection과 GiST 유지. 비교군 C만 공개본별 보조 테이블에 셀을 미리 계산한다. | 활성 좌표와 키의 일대일 대응, 발행 시간과 추가 저장량 기록 |
| 2. 화면 안 후보 확정 | 같은 revision의 ACTIVE 장소를 bbox·지역·분류로 먼저 제한한다. 분류 포함은 EXISTS로 검사하고 장소 ID를 한 번만 센다. Point의 정확한 좌표 경계를 포함해 대조한다. | 여러 분류에 속한 장소 1건, 같은 좌표의 다른 장소 2건. 네 변의 경계 누락·외부 혼입 0 |
| 3. 줌과 밀도별 집계 | 기존 PLACE·행정구역 분기를 유지하고 CLUSTER 계산만 교체한다. 원본 후보에서 셀별 개수·평균 좌표·최소/최대 좌표·분류별 고유 장소 수를 계산한다. | 상한 이내, COMPLETE이면 `sum(items.count) = totalCountInViewport`. 다중 분류의 합을 장소 수로 사용하지 않는다. |
| 4. 중복 조회와 캐시 | 정확히 같은 요청을 처리 중이면 프로세스 내에서 한 번만 집계한다. 경계가 다른 조회에는 결과 전체를 돌려주지 않는다. | 동일 키 동시 20건에서 집계 실행 1회 목표. 공개본이 바뀌면 이전 결과 재사용 0 |
| 5. 비교 실행과 복귀 | 고정된 공개본의 요청을 격리 DB에서 재생한다. 결과 차이를 기록한 뒤 승인 시 소량의 읽기 요청으로 검증한다. | 정합성 오류 1건이라도 발생하면 후보 중단. 기존 경로로 전환하고 실험 캐시를 격리한다. |

**보조 모델 제안**. `map_place_read_projection(revision_id, place_id)` 한 행에 `map_place_cell_projection` 0~1행이 연결된다. C가 준비된 revision은 활성 장소 전부에 행이 있어야 한다. 두 UUID를 복합 PK이자 원본에 대한 복합 FK로 두고 원본 정리 시 CASCADE한다. `h3_r7, h3_r8, h3_r9`는 각각 NOT NULL인 소문자 16진 문자열로 저장한다. 발행 작업에서 유효한 셀인지, 각 해상도가 맞는지 검사한다. 인덱스 후보는 `(revision_id,h3_r8,place_id)`부터 실험한다. bbox 우선 조인에서 쓰이지 않으면 추가하지 않는다. 플래너 방문·직접 입력 장소·커서에는 이 키를 영속화하지 않는다.

발행 시 경도·위도를 읽고 [H3 latLngToCell](https://h3geo.org/docs/api/indexing/)에 **위도, 경도, 해상도** 순으로 각각 전달한다. [polygonToCells의 기본 중심점 판정](https://h3geo.org/docs/api/regions/)만 사용하면 화면 안에 장소가 있어도 중심점이 화면 밖인 셀을 놓칠 수 있다. 초기안은 PostGIS로 후보를 먼저 구하고 그 결과만 셀별로 묶는다. 과거 공개본부터 분할 적재하고 검사 완료된 revision만 C에 허용한다. 일부 키가 없을 때는 요청 전체를 A로 처리한다. 공개 카탈로그 발행과 플래너 쓰기를 실험 성공 여부에 묶지 않는다.

### 9.3 같은 API 안에서 비교할 세 가지 집계기

| 구분 | 셀 결정 규칙 | 주의할 점 |
|---|---|---|
| A · 현재 | `floor((lng-west)/step)`, `floor((lat-south)/step)`. step은 두 변 중 긴 쪽의 다음 표현 가능 값을 `floor(sqrt(limit))`로 나눈다. | 지도가 움직이면 같은 격자 번호가 다른 땅을 가리킬 수 있다. |
| B · 고정 사각형 | 원점과 줌별 간격을 고정한다. 예비 실험의 원점은 127.13, 35.80이고 간격은 첫 화면의 0.04°를 기준으로 정한다. | 실제 비교에서는 기기별로 폭을 다시 계산하지 않는다. 상한 초과 시 간격을 2배씩 넓힌다. |
| C · H3 | 레벨 1~5의 과밀 지역은 r9, 6은 r8, 7은 r7부터 시작한다. 더 넓은 레벨의 CLUSTER 대체 경로는 A를 유지한다. | 셀 수가 상한을 넘으면 r9 → r8 → r7 순으로 원 좌표에서 계산해 둔 키로 다시 묶는다. |

B는 두 번 확대 후, C는 r7에서도 넘치면 A로 돌아간다. 후보를 LIMIT으로 먼저 자르지 않는다. 집계가 완성된 뒤 항목을 안정적으로 정렬한다. 실험용 집계 ID 예시는 `cluster:h3:8:8830c43b17fffff`다. B는 간격 단계와 격자 좌표를 포함한다. FE는 ID를 문자열로만 다룬다. 같은 셀도 현재 화면에 포함된 장소로 center·bounds·count를 다시 구한다. 신규 필드나 모드를 v1에 끼워 넣지 않는다. 공개 전에는 기존 `map-zoom-v1`의 의미와 기존 앱의 ID 의존성을 회귀 검증하고, 변경이 필요하면 별도 계약으로 검토한다.

**캐시와 경합**. [기존 저장소](../../../modules/catalog/src/main/java/com/yrootlab/onmaru/catalog/application/query/mapinfo/CachingMapInfoViewportStore.java)와 [설정](../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/map/viewport/MapInfoViewportConfiguration.java)의 기본값은 결과 256개, TTL 30초, 오류 시 추가 30초, SQL timeout 1,500ms다. 실험 키는 `전략 버전 + 확정 revision + 잘린 bbox + zoomLevel + category + regionCode + language + 유효 limit`이다. 임의 반올림을 하지 않는다. 같은 키의 대기자 한 명이 취소돼도 나머지 대기를 중단하지 않는다. 완료·실패 시 진행 중 키를 제거하고 예외를 캐시하지 않는다. 캐시 적중 때의 공개본 확인 SQL과 실제 집계 SQL을 따로 센다. 이전 공개본으로 새 요청에 응답하지 않는다. STALE은 같은 공개본의 기존 오류 허용 범위에서만 반환한다. 이후 셀 단위 캐시는 셀 전체 포함을 입증하고 같은 필터를 적용할 수 있을 때만 검토한다.

### 9.4 먼저 확인한 결과와 채택 기준

저장소 루트에서 `uv run --script docs/planning/map-collab/planner-draft/viewport_replay.py`로 [합성 실험](planner-draft/viewport_replay.py)을 실행한다. 시드 1003, 전주 부근의 균일 분포 2,400점, 0.04° × 0.03° 화면을 매번 폭의 5%만큼 동쪽으로 이동한 21개 화면이다. 분모는 연속한 두 화면에 모두 남아 있던 장소를 20번에 걸쳐 센 값이다.

| 방법 | 같은 장소의 셀 변경 | 화면당 최대 셀 | 연속 등장한 동일 키 중 구성원까지 일치 |
|---|---:|---:|---:|
| A | 7,159 / 22,730 (31.50%) | 42 | 0 / 840 |
| B | 0 / 22,730 | 48 | 688 / 902 |
| C · r8 | 0 / 22,730 | 35 | 397 / 622 |

**해석**. 고정된 키로 화면 이동 중 장소 소속을 유지할 수 있었다. H3에서도 225회는 같은 키의 구성원이 바뀌었다. 셀 크기가 서로 다르고 단일 장소의 실제 응답 ID 변환은 모델링하지 않았다. 이 수치로 DB 속도, 캐시 적중률, 실제 오버레이 재생성률을 주장할 수 없다.

**다음 측정**. FE 요청 수정을 고정한 뒤 같은 공개본·필터·경로·기기에서 전주 밀집지, 외곽, 전국, 동일 좌표 밀집, 5↔6↔7 줌 왕복을 재생한다. A/B/C의 화면당 항목 수 분포도 맞춰 비교한다. 캐시 비움·예열을 나누고 동시 사용자 1·20·50명별로 30초 예열 후 3분씩 3회 실행한다. 정확한 bbox 기준 장소 집합과 셀별 구성원을 응답 변환 전에 비교한다. 합계만 같은 누락·중복도 실패다.

- BE는 모드별 p50/p95/p99, SQL 횟수·시간, `EXPLAIN (ANALYZE, BUFFERS)`의 읽은 블록과 행 수, 응답 바이트, 동시 요청 병합률, 캐시 적중률, fallback 비율, 발행 소요·추가 용량을 기록한다. 원 좌표와 방 ID는 지표 라벨에서 제외한다.
- FE는 C17~C22와 함께 사용자 조작당 요청 수, 지도 안정화 시간, 재사용·교체한 마커 수를 기록한다. 동일 재생 구간 ID로 BE 결과와 연결한다.
- 제안 기준은 누락·중복·오래된 응답 반영 0건을 먼저 통과한 뒤, B 대비 C가 밀집 지역 p95 또는 DB 읽기 블록을 20% 이상 줄이고 다른 구간의 p95 악화가 5% 이내일 때 C를 검토하는 것이다. B도 A 대비 실사용 이득이 없으면 A를 유지한다. 이 기준과 운영 전환은 팀 승인 전이다.

