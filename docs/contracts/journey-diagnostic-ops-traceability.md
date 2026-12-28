# 탐색 운영 관측 추적성

기존 고정 [FE/BE 입력 matrix](../specs/traceability/fe-be-traceability-matrix.md)는 upstream snapshot으로 보존한다. #893의 추가 API/운영 요구 매핑은 이 문서와 OpenAPI에서 관리한다.

## 운영자 탐색 관측 (#893)

| 화면/요구 | API | 데이터 | 경계 |
|---|---|---|---|
| 실패함·평가 후보 내보내기 | `GET /api/v1/admin/journey-diagnostics/failures`, `/{turnId}/evaluation-candidate` | #892 진단/턴 | ADMIN만, safeQuery만, 삭제/탈퇴 재검증, 서명 cursor |
| 일일 관측과 경고 | `GET /api/v1/admin/journey-diagnostics/daily` + 시간 집계 | V064 aggregate/outbox/local receipt/Discord webhook sink | AQR/거절률 NOT_MEASURED, proxy·coverage 분리, Discord는 기본 비활성·수치만 전송 |
