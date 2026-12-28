# 탐색 진단 실패함과 관측 운영 (#893)

#892의 진단을 읽는 관리자 API와 DB 집계/outbox를 제공한다. 비공개 roadmap의 D9(목표)/D10(관측 백엔드)는 제안 상태이며 이 구현이 정책 확정을 뜻하지 않는다. 관리형 모니터링 스택이나 외부 전송 채널은 추가하지 않는다.

## 인가와 개인정보 경계

모든 API는 기존 관리자 access JWT 검증(만료·폐기 정책 포함)을 거친 `ADMIN` 역할만 허용한다. `EDITOR`는403, 일반 사용자 쿠키나 Bearer 누락/오류는401이다. 검증 전에 DB 조회나 UUID/날짜 parsing을 하지 않는다. 모든 응답은 `Cache-Control: no-store`다.

- `GET /api/v1/admin/journey-diagnostics/failures`: KST 접수일 `from`/`to`(양끝 포함), 최근90일 중 최대31일, `limit`1..100(기본20). 기본 기간은 오늘 포함7일이다. 실패는 `FAILED` 또는 `COMPLETED`의 `NO_RESULTS`/`CLARIFICATION_REQUIRED`이며 사용자 취소는 제외한다. 사유코드 필터와 `(created_at,id)` keyset pagination을 사용한다. cursor는 기존15분 HMAC/키회전 정책으로 resource/기간/사유/limit에 결합한다.
- `GET /api/v1/admin/journey-diagnostics/daily?day=YYYY-MM-DD`: KST 접수일 하루, 기본 오늘. 삭제를 즉시 반영하기 위해 원본에서 다시 계산한다. 집계 snapshot이 더 최신인 것처럼 반환하지 않는다.
- `GET /api/v1/admin/journey-diagnostics/failures/{turnId}/evaluation-candidate`: `maskedQuery`와 닫힌 `failureCode` 두 필드만 반환한다. 자동 평가셋 추가/외부 전송은 하지 않는다. 원문·회원ID/hash·turn/run ID·AI payload는 export에 포함하지 않는다. 개인정보 관문 이전/마스킹 질문 없는 턴은404이며 원문으로 복원하지 않는다.

질문은 #892의 SafeQueryFactory 이후 `diagnostics.safeQuery`가 쓴 열만 읽는다. `discovery_turns.query_text`는 조회하지 않는다. 단계 요약도 닫힌 코드/숫자 projection을 다시 거쳐 임의 JSON을 반환하지 않는다. 삭제된 대화, 만료 게스트, 탈퇴 중 회원, 90일 초과 데이터는 source 관계를 재확인해 제외한다. 조회는 SQL statement snapshot 시점에 선형화된다. 삭제 완료 후 시작한 새 조회/export에는 해당 행이 없지만, 삭제 전에 선형화된 진행 중 응답이나 이미 운영자가 내려받은 파일의 회수는 이 API가 보장하지 않으므로 승인된 평가셋 관리 절차에서 보존/삭제를 다뤄야 한다.

## 분자·분모와 미관측

일일 cohort는 **KST 접수일**, 시간 cohort는 **완료된 UTC hour에 접수된 턴**이다. `[from,to)`로 경계를 자른다. 종료 관측은 진단의 `COMPLETED`/`FAILED`/`CANCELLED`이며 원래 run이 삭제돼도 진단/턴으로 집계한다. `received`는 원본 턴, `diagnosed`는 진단이 있는 턴, `terminal`은 종료가 관측된 턴이다. `received-terminal`은 진행 중/진단 누락/종료 metadata 누락을 구별할 수 없는 미관측 수다.

| 항목 | 분자 / 분모 또는 표본 | 한계 |
|---|---|---|
| AQR / False Rejection Rate | `NOT_MEASURED` | 답할 수 있음/필요한 되묻기 라벨이 없어 추정 숫자를 만들지 않음 |
| answerProxy | COMPLETED이며 immutable turn `ordered_refs`≥1 / 취소를 제외한 진단 종료 턴 | 근거의 품질/지원범위 라벨까지 증명하는 AQR 아님 |
| nonAnswerProxy | 위 분모 중 answerProxy가 아닌 턴 / 같은 분모 | 실패·되묻기·결과 없음 포함, 잘못된 거절률 아님 |
| firstTurnClarificationRate | 실제 대화 첫턴이 COMPLETED/CLARIFICATION_REQUIRED / 종료 관측된 첫턴 대화 | 취소/실패 첫턴도 분모에 포함. cohort의 `firstTurns`와 `firstTurnsObserved` 차이는 미관측이며 follow-up은 첫턴으로 세지 않음 |
| llmFallbackRate | llmFallback=true / 시도와 fallback 결과가 관측된 턴 | llmUsed=true+fallback boolean 또는 fallback=true로 시도를 확인. 양쪽 boolean/positive fallback이 없으면 llmUnknown, 생성 fallback은 추정하지 않음 |
| backendP95Ms | 취소를 제외한 진단 종료 턴 중 유효한 backendTotal(0..300000ms)의 percentile_cont(.95) | 실행 시작→종료 proxy, 사용자 첫 카드 E2E가 아님. legacy 지연을 복원하지 않음 |
| answer/clarificationP95Ms | 위 표본 중 실제 답변/되묻기 각각 | 표본 수는 funnel의 answer_latency_samples/clarification_latency_samples |
| funnel | 검색/근거/생성별 관측된 턴 수와 양성 턴 수 | candidate 합계와 턴 수를 섞지 않으며 미측정을0으로 대체하지 않음 |

각 Rate는 numerator/denominator/value를 반환하고 분모0의 value는null이다. `legacy`도 종료 status가 있으면 종료 횟수에는 포함하지만 없는 metadata/latency는 unknown/표본 제외다. 첫턴 판정은 해당 대화의 원본 턴 전체를 비교하므로 cohort 이전 첫턴을 후속 첫턴으로 재분류하지 않는다. query timeout은5초, source 기간/페이지를 제한하며 임의 전체 dump는 제공하지 않는다.

## 집계와 알림 설정

기본값은 `onmaru.journey.diagnostics.ops.aggregation-enabled=true`, `alerts-enabled=false`, `sink-mode=DISABLED`, 모든 임계값 미설정이다. 집계는1시간 fixed delay(시작 지연60초)로 닫힌 최근2개 hour와 그 KST 일일 snapshot을 갱신해 경계에서 늦게 끝난 턴을 다시 관측한다. API의 live 집계와 같은 정의를 사용한다. 재방문 범위는 최근2개 닫힌 hour뿐이다. 장기 중단이나2시간을 넘긴 지연 종료는 과거 aggregate/알림에 자동 반영되지 않을 수 있으며 전체 backfill을 보장하지 않는다. 이때 API의 보존 기간 내 live 조회는 현재 원본을 반영하지만 과거 snapshot/경고의 완전성을 뜻하지 않는다. 별도 backfill 명령과 과거 경고 재발송은 구현하지 않았다. 운영에서 임계 평가를 준비하려면 별도 검토한 아래 값을 명시한다.

- `alerts-enabled`, `policy-version`, `min-samples`(기본20)
- `non-answer-rate` / `answer-rate-drop` / `provider-error-rate`:0..1. 미설정 rule은 평가하지 않음
- `backend-p95-ms`:0..300000, 충분한 latency 표본 필요
- `sink-mode=LOCAL`: DB local receipt에만 기록
- `sink-mode=DISCORD`: `ONMARU_JOURNEY_DIAGNOSTICS_OPS_DISCORD_WEBHOOK_URL`로 sanitized 수치 알림을 Discord webhook에 전송한다. 기본값은 `DISABLED`이며, HTTPS Discord webhook만 허용한다. connect timeout은 기본2초, request timeout은 기본5초다.

답변 proxy 하락은 직전 시간 cohort에도 최소 표본이 있을 때 절대 비율 차이로 비교한다. 제공자 오류는 AI_TIMEOUT/AI_SERVICE_UNAVAILABLE/AI_CIRCUIT_OPEN/PROVIDER_ERROR의 관측 비율이며 모든 실패를 제공자 오류로 추정하지 않는다. 임계와 정확히 같은 값은 초과가 아니다. 시간/일 집계와 알림은 민감 문구/ID/hash 없이 수치만 보관한다.

## 중복·재시도·장애

outbox의 `(window_start,rule,policy_version)` unique 제약은 **동일 정책·시간의 논리 이벤트**를 한 번 만든다. 정책 version을 바꾸면 같은 시간에 새 이벤트가 생길 수 있다. 이것이 외부 exactly-once 전송 보장은 아니다.

- claim은 `FOR UPDATE SKIP LOCKED`와30초 lease/token, 한 번에1개·한 tick최대20개다. 기존 token으로 새 lease를 ack할 수 없다.
- alert UUID는 재전달에도 고정인 idempotency key다. Discord webhook은 수신자 측 durable dedup을 제공하지 않으므로 ack 직전 프로세스 중단 시 중복 알림이 가능하다. Discord adapter는 질문·회원·ID 없이 rule/window/수치만 보내며 request timeout은 기본5초다.
- 수신 성공 뒤 ack 전 중단 시 같은 이벤트가 재전달될 수 있다. LOCAL receiver는 PK(alert_id)로 한 번의 효과만 기록한다. 다른 외부 receiver의 중복 효과는 보장하지 않는다.
- 실패 시30/60/120/240초 backoff, 최대5 attempts 후DEAD다. 만료된 마지막 lease도DEAD로 전환한다. DEAD 재활성화/외부 재전송은 구현하지 않았고 운영 판단이 필요하다.
- sink가 없거나 disabled이면 claim/전송하지 않는다. DB·sink 장애는 이 관측 작업에서 격리되고 추천 경로를 호출하거나 막지 않는다. 로그는 고정 stage만 기록하며 예외 문구/질문/식별자는 기록하지 않는다.
- aggregate/outbox는 bucket/window 기준90일 뒤 테이블별1000개 단위로 정리한다. local receipt는 alert FK cascade로 삭제한다. outbox에는 문구/개별 턴·회원 데이터가 없으므로 원본 삭제 후 재노출 경로가 없다.

## 검증과 출시 전 조건

고정 clock의 KST 자정/UTC hour 경계, 첫턴·취소·legacy·unknown 분모, 표본 p95, 인가·cursor 변조/필터 변경, 삭제/탈퇴/export/90일 제한, outbox 동시성·lease 탈취·ack 전 중단·backoff·최종DEAD·LOCAL dedup·Discord webhook URL/timeout/2xx 검증을 회귀 검증한다. Discord webhook은 운영 secret 등록과 시험 알림 승인 후 production에서만 명시적으로 활성화한다. 스테이징은 임시 미운영한다.
