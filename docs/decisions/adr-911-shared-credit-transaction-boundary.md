# ADR-911 shared credit transaction boundary (설계 초안)

## 구조 blocker

현재 AdmissionStore, durable worker queue/run 생성, controller가 서로 독립 JDBC transaction을 소유한다. 따라서 PR912의 adapter seam과 nullable projection만으로는 reserve·link·enqueue를 원자화할 수 없으며, 승인 전 controller/queue 코드를 부분 변경하지 않는다.

## 다음 단계 설계

- **queue intent/run schema**: requestId/idempotency key unique intent row를 먼저 기록하고 run 생성과 연결한다. intent 상태는 `RESERVED`, `ENQUEUED`, `CONSUMED`, `FAILED`를 CAS로 전이한다.
- **shared boundary**: Admission active counter/reservation, monthly ledger reserve/link, intent insert를 하나의 DataSource transaction에서 수행한다. 부분 실패는 전체 rollback이며 기존 `AdmissionService.reserve` public 경로는 호환 adapter로 유지한다.
- **consumer recovery**: worker consumer는 intent lease/attempt를 사용해 재시작 후 재처리하고, terminal 결과 저장과 ledger `CHARGED`/`RELEASED` 전이를 동일 request token으로 멱등 수행한다. sweeper는 만료 lease만 release한다.
- **#891 compatibility**: 기존 active slot 감소 및 refund eligibility 규칙을 단일 reservation mapping으로 재사용하고, assistant 응답이 반환된 `PROPOSE_BOARD`/`NO_RESULTS`/`ASK_CLARIFICATION`은 charge, 서버 오류/timeout/취소/응답 미반환은 release한다.
- **invariants**: 동일 member/requestId는 하나의 ledger만 생성하고, terminal 상태는 단방향 CAS로 중복 차감·중복 환불을 금지한다. queue 실패 시 orphan reservation이 남지 않아야 한다.
- **polling projection**: run→requestId→ledger를 별도 nullable projection query로 읽어 `remainingMonthlyCredits`, period, nextResetDate를 외부 응답에 additive하게 조립하며 legacy snapshot JSON은 변경하지 않는다.

승인 전에는 이 설계에 근거한 Admission/queue/controller 구현을 추가하지 않는다.
