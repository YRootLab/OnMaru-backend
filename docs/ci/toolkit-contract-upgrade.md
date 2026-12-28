# Toolkit 계약 및 고정 ref 갱신

Issue #867 / Toolkit #150. 워크플로와 실행 증적 producer의 ref를 Toolkit `a1f6fdcc9c2d5c4f7a44edf2f0b5162ea084b23a`로 통일한다. 이 커밋은 혼합 미등록 경로 전체 실행 fallback과 YAML 입력 타입 검증을 포함한다.

Gradle 추출과 드리프트 검사는 consumer `scripts/benchmark/module-catalog-drift.mjs`가 계속 소유한다. Toolkit의 계획 출력 버전은 기존 `version: 1`이다. 현재 CI의 `compile-affected-plan.mjs`는 consumer 고유의 full-suite tier와 문서 정책을 구현하므로 Toolkit planner로 자동 대체하지 않는다.

검증: 실제 settings/build를 대상으로 drift 검사 성공. workflow/caller/catalog/observability 관련 Node 테스트 및 정확한 고정 커밋에서 추출한 실제 Toolkit으로 observability 연동 테스트를 실행한다. offline fixture와 실제 연동을 구별한다.

관찰: CI run 49690749125 (SHA 976bf5869f60e17fbe73737278d79de0780b368f)에서 Backend Tests 및 verify 성공을 확인했다. 이는 선택 테스트 실행 증거이며 동일 SHA full regression 대조나 성능 목표 달성 증거는 아니다.

추가 required 승격 기준: 최소 10개 Java 변경 PR에서 동일 SHA full regression과 선택 계획을 비교하고 모듈 누락 0건, 실패/flake 악화 없음. 직접·역의존 변경, 삭제/rename, 공통 설정·미등록 경로를 포함한다. mismatch가 생기면 전체 실행으로 rollback한다. 실제 표본을 확보하기 전 required check나 branch protection을 변경하지 않는다.
