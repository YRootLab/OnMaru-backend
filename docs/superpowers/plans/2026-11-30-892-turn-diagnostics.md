# #892 턴 진단 및 반응 수집 계획

**Goal:** 승인된 #892 AC 범위에서 모든 종료 턴의 진단 1행, 반응 이벤트, 삭제/90일 보존을 구현한다.

**Architecture:** run/turn 종료 전이에 DB 진단 행을 연결하고 결과 저장과 같은 트랜잭션에서 AI 단계 요약을 갱신한다. Plan/execute 경계는 개인정보 관문을 통과한 safeQuery와 닫힌 진단 필드만 전달한다. 반응 API는 기존 actor resolver/CSRF/idempotency 경계를 재사용한다.

**Constraints:** #894/#895/#898 기능(되묻기 루프/근거 등급/계획 v2)은 구현하지 않는다. 운영 질문 원문·반응 자유입력·회원 ID·임의 AI JSON을 진단/로그/지표에 저장하지 않는다. 회원 해시는 턴별 무작위 salt를 사용하고 salt는 보관하지 않아 턴 간 연결을 막는다. 삭제는 hash 역조회 대신 기존 owner 관계로 처리한다.

- [x] V063과 registry/schema: diagnostics/reactions, 한 턴·run 한 행 제약, terminal/turn 초기화, soft delete/withdrawal 삭제 trigger, 90일 cleanup.
- [x] 안전 진단 모델/포트 및 테스트: AI #120 optional stepSummary/failureCode를 닫힌 제한으로 수용, hash canonicalization에서 진단 metadata 제외; 계획 v2는 기존처럼 거부.
- [x] SafeQueryFactory 경계 및 PlanExecute/결과 저장 연결: 실패 이전에도 안전 질문/권한 버전 기록, 결과 persist 트랜잭션의 metadata 갱신, 종료 trigger로 되묻기·실패·취소 보완.
- [x] 반응 API/계약: 소유권·CSRF·Idempotency-Key, 닫힌 event type과 UUID target만 허용, 자유입력 내용은 받지 않음.
- [ ] JDBC/계약/웹/개인정보/삭제/보존/경합 회귀 검증, 필수 CI 및 리뷰 후 PR. merge/배포 없음.
