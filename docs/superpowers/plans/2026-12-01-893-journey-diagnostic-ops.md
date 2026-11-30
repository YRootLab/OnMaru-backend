# #893 진단 실패함·집계·알림 계획

- Issue893 OPEN/미배정/중복PR 없음, develop46181c04에서 feature/893-journey-diagnostics-ops 분기.
- D10 DB+로그/D9 목표는 비공개 roadmap에서 아직 제안 상태다. Issue가 허용한 DB 구현만 진행하고 알림 임계·전송은 기본 disabled로 유지한다. 운영 배포/외부 실제 전송 없음.

## AC 매핑

1. 기존 AdminAuthenticator의 유효한 관리자 Bearer 및 ADMIN 역할을 모든 조회/export에 먼저 적용. 서명 cursor는 resource/날짜/사유/limit와 결합한다. no-store, query timeout/페이지100/최대31일/90일 보존 경계를 둔다.
2. 실패함은 FAILED 및 완료된 NO_RESULTS/CLARIFICATION_REQUIRED 턴, export는 safeQuery 경로의 maskedQuery+닫힌 사유코드만. 질문 원문/회원/hash/AI payload는 노출하지 않고 삭제/탈퇴 관계를 재확인한다.
3. 시간당 DB 집계와 unique outbox(window,rule,policy). stable alertId, lease token, 제한 재시도/backoff 및 local sink의 durable dedup을 검증한다. 외부 exactly-once는 보장하지 않으며 외부 채널/실발송은 별도 승인 필요.

## 지표 정의

- KST 접수일 cohort, 시간 알림은 완료된 UTC hour에 접수된 턴 cohort. 진단 terminal 상태(COMPLETED/FAILED/CANCELLED)를 사용하고 누락/legacy/진행중은 unknown coverage로 별도 표시한다.
- AQR/잘못된 거절률: 라벨 부재로 NOT_MEASURED. 답변 proxy는 immutable turn ordered_refs≥1/취소를 제외한 진단 종료 턴, non-answer proxy는 그 여집합. 실패도 분모, 취소는 별도 수치.
- 첫턴 되묻기: 해당 cohort의 실제 대화 첫턴 중 진단 종료가 관측된 대화가 분모, 그중 clarification 완료가 분자. 첫턴 진단 미관측은 별도 coverage.
- LLM fallback: llmUsed=true 또는 llmFallback=true로 시도가 관측된 턴이 분모. fallback=true가 분자, 필드 부재는 unknown. 생성 fallback을 추정하지 않는다.
- p95는 backendTotal 측정값이 있는 비취소 종료 턴의 표본. 시작→종료 proxy이며 첫 카드 E2E라고 부르지 않는다. legacy 값은 복원하지 않는다. 답변/되묻기 표본도 별도 반환한다.
- funnel은 단계별 관측표본/양성 턴 수로만 표현하고 미측정을0으로 오인하지 않는다.

## 구현/검증 순서

- [x] V064 registry/schema, 집계/outbox/local receipt 및90일 정리
- [x] operations 지표/정책/포트와 단위 회귀
- [x] JDBC bounded 조회/export/집계 및 outbox lease/retry/dedup 회귀
- [x] ADMIN 인가/cursor/privacy 웹 및 계약 회귀
- [ ] CI/리뷰/로그 정리/한국어 PR, merge 전 외부 리뷰

충돌 예상: registry/schema/마이그레이션 최신버전 테스트, admin 계약/traceability, handoff/CHANGELOG. #894/#895/#898 수정 없음.
