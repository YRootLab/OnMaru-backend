# Reasoning & Product Origin: CI Plan Compiler

## 1. 사용자와 이용 맥락

주 사용자: PR 작성자, 리뷰어, CI 운영자. PR을 올리면 Actions job 이름만으로 어떤 검증이 실행되는지, 어떤 모듈이 영향을 받았는지 빠르게 판단할 수 있어야 한다.

## 2. 문제 원인 → 불편 → 제공 가치

- [확인됨] Gradle 멀티모듈 구조만으로 CI가 Git 변경을 테스트 선택으로 변환하지 않는다.
- [확인됨] 현행 selector는 backend 경로 변경 여부와 넓은 job 그룹을 연결한다. backend 변경이면 고정 Gradle task 집합 전체를 실행한다.
- [확인됨] shadow Toolkit module plan은 존재하지만 required test 실행에는 연결되지 않았다.
- [확인됨] 기존 `Java lane` 표현은 AI/비개발자에게 검증 목적을 바로 설명하지 않는다.
- 사용자 가치: 이름만 보고 작업 범위를 이해하고, 향후에는 불필요한 테스트를 줄이되 불확실한 변경에서 전체 검증을 보장한다.

## 3. 합의된 의사결정

대화에서 사용자 확인: 이름은 영어 개념과 한국어 설명을 병기한다. CI compiler 단계도 Change Set → Module Mapping → Dependency Analysis → Test Plan Compilation → Safety Fallback → Test Execution → Evidence → Required Verdict 순서로 설명한다.

## 4. 결정 기록

| ID | 주제 | 결정 | 대안/이유 | 상태 |
|---|---|---|---|---|
| DEC-01 | 화면 이름 | `Backend Tests · 백엔드 전체 회귀 테스트`처럼 영어+한국어 사용 | `Java lane`은 업무 의미 불명확 | [확인됨] workflow diff에 반영 |
| DEC-02 | Stable identity | `CI`, 내부 job IDs/needs/output keys와 `verify` 이름 유지 | 표시명 변경으로 required check/collector 식별 깨지는 위험 | [확인됨] |
| DEC-03 | 영향 테스트 실행 | 검증된 catalog edge로 PR module test 선택, 공통/불명확 경로는 full suite | 안전망 없는 module selection은 false negative 위험 | [구현 Implemented] |
| DEC-04 | job 분할 | 한 Gradle invocation 유지, 필요 시 명확한 step 이름 | 별도 runner는 setup/checkout/config 비용을 반복할 수 있음 | [제안 Proposed] |
