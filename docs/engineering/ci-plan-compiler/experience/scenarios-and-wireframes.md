# Developer Journey & Pipeline States: CI Plan Compiler

## 사용자와 목표

PR 작성자는 테스트 명칭을 해석하는 대신 검사 목적을 알아보고 싶다. 리뷰어는 무엇이 실행됐고 전체 검증으로 전환됐는지 근거를 보고 싶다. 운영자는 required check identity가 안정적으로 유지되길 원한다.

## 현재와 목표 흐름

| 단계 | 지금의 마찰 | 기능 개입 | 목표 체감 |
|---|---|---|---|
| PR diff | backend 변경이 큰 테스트 그룹으로만 분류됨 | FEAT-01 Change Set | 변경 입력을 확인 가능 |
| 경로 해석 | Gradle 모듈/의존 영향과 분리 | FEAT-02 Module Mapping + Dependency Analysis | 직접/전이 영향이 설명됨 |
| 계획 | 고정 task 집합 | FEAT-03 Test Plan Compilation | 선택 이유와 task가 산출됨 |
| 불확실성 | 위험 분류가 planner에 완결 연결되지 않음 | FEAT-04 Safety Fallback | 전체 검증으로 fail closed |
| 실행/판정 | 전체 테스트 후 `verify` 종합 | FEAT-05 Evidence + Required Verdict | 실행 범위와 결과를 추적 가능 |

## UC

- UC-01 PR 변경 검증: Change Set → 넓은 job selection → 검사 실행 → verify 결과.
- UC-02 Shadow 비교: 모듈 계획을 계산해 artifact로 남기며 현재 required 테스트 결과에는 영향 없음.
- UC-03 불확실한 변경: 향후 미분류/root/shared/schema/graph error/0 selection이면 full plan으로 전환.

## Pipeline wireframe / 상태

```text
Change Set → Module Mapping → Dependency Analysis → Test Plan Compilation
     → Safety Fallback? ── yes → Selected Tests ─┐
                           └─ no → Full Suite ───┴→ Evidence → Required Verdict
```

- Empty: 변경 경로 없음/계산 불가. 현재 selector는 빈 입력이면 모든 check 그룹을 선택한다.
- Loading: Actions job 진행 중. 단계별 상세 compiler UI는 [제안]이다.
- Normal: 계획과 실행 결과 일치, 필수 job 성공.
- Error / Drift: 계획/catalog drift, task 누락, 선택 결과 불일치. 목표 동작은 전체 검증 fallback 또는 실패 처리.
