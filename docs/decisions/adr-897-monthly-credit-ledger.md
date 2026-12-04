# ADR-897 월간 AI 크레딧 원장

## 결정

BE가 KST(Asia/Seoul) 매월 1일을 기간 경계로 월 20회를 권위 관리한다. `PROPOSE_BOARD`, `ASK_CLARIFICATION`, `NO_RESULTS`처럼 assistant 응답이 반환된 실행은 결과가 비어 있어도 1회 차감하고, 인증·권한 거절·검증/서버 실패·취소·timeout 또는 응답 미반환은 예약을 반환한다.

예약은 `requestId`와 `Idempotency-Key`를 함께 기록하며 동일 회원·키는 원자적으로 한 번만 생성한다. 멱등 원장은 월 경계를 넘는 재전송을 방지하도록 최소 31일(또는 원장 보존기간) 이상 보존해야 하며, 외부 AI usage metadata는 관찰용일 뿐 잔액 계산 권한이 없다.

## 경계와 미완료

잔액과 월경계는 BE 원장만 계산한다. 운영 JDBC adapter와 `remainingMonthlyCredits` HTTP 응답/월별 조회 endpoint 연결은 기존 실행 경계에 맞춰 별도 통합 단계에서 연결하며, 이 ADR의 참조 구현은 계약 회귀 테스트용이다. 운영 배포·플래그 변경은 이 결정에 포함하지 않는다.
