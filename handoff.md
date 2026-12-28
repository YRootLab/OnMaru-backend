# 진행 중 작업 재개 안내

기준일: 2026-12-22. 기본 작업 브랜치는 `develop`이며, 새 변경은 Issue 번호가 포함된 작업 브랜치와 PR로 진행한다. 완료된 PR은 #1004(축제 API, develop 병합), #1001(Toolkit 계약), #998(locale 입력), #935/#936 및 FE #497/#498(온보딩)이다. 열린 PR은 없다.

## 남은 Issue

### [#865](https://github.com/YRootLab/OnMaru-backend/issues/865) — 후기 지역 집계

- 현재 운영 응답은 `unassignedCount=2001`, `kr-11`/`kr-45` 후기 수 0으로 재현된다.
- V073은 코드에 병합됐지만 2026-12-21 production workflow #50682920430에서 `migration-gate`와 `production-deploy`가 skipped 됐다. workflow success를 migration 적용 증거로 취급하지 않는다.
- 다음: migration 및 catalog mapping 적용 여부를 읽기 전용으로 확인하고 원인을 특정한다. 안전한 변경과 검증 후 명시 승인된 Git Flow release/deploy를 거쳐 재조회한다. API의 unassigned 0 및 지역별 집계 정상값을 수용 기준으로 삼는다.

### [#843](https://github.com/YRootLab/OnMaru-backend/issues/843) — locale 다국어 대응

- PR #998에서 locale query/header 수용은 완료했다. 전체 이슈는 공급자 조사와 사용처 연결이 남아 재개방했다.
- 공식 자료상 TourAPI `EngService2`, `JpnService2`, `ChsService2` 및 Odii `langCode`(`ko`, `en`, `cn1`, `jp`)가 존재한다. 현재 키의 각 서비스 권한과 실제 필드 동등성은 미확인이다.
- 다음: secret 값 노출 없이 각 서비스 호출 권한과 응답 contract를 검증한다. Odii 운영 수집 언어와 현재 language별 row 수를 확인하고 Sorimaru locale 연결 범위를 정의한다. 기능 코드·계약 테스트와 결과 문서를 PR에 포함한다.

### [#867](https://github.com/YRootLab/OnMaru-backend/issues/867) — CI 측정 및 영향 테스트

- #901/#902/#908/#920/#921/#926/#1001 병합. 최근 #1001은 Toolkit 증거 계약 ref를 맞췄다.
- 남음: representative workload cohorts, 계층별 collector/evidence 완결성, fail-closed affected planner/회귀 증거 및 Toolkit/Grafana 승격 기준. 이슈 본문과 PR #1001 검증 범위를 다시 대조한다.
- 다음: 수용 기준별 구현·실험 목록을 분리하고 고정 SHA의 측정 결과를 보강한다. 성능 비교와 exact run/artifact evidence가 재현되기 전에는 전체 완료로 닫지 않는다.

### [#884](https://github.com/YRootLab/OnMaru-backend/issues/884) — 여정 카드와 SSE

- PR #883은 develop에 병합됐지만 실제 staging 수용 검증은 미완료다.
- 다음: staging에서 V061, 필요한 AI engine 버전과 함께 로그인 회원의 turn 카드, evidence/빈 결과 사유, SSE item step/count를 검증하고 run evidence를 기록한다. 기능 응답과 SSE 결과가 일치해야 종료한다.

### [#1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) — 지도 공동 편집 여정 설계

- 사용자가 2026-12-22 보류를 지시했다. Figma 링크도 제공되지 않았다.
- 다음: 재개 요청과 기존 OnMaru Figma URL을 받은 뒤 화면·상태·API 계약·스크린샷을 검토한다. 보류 중에는 작업하거나 닫지 않는다.

### [#578](https://github.com/YRootLab/OnMaru-backend/issues/578) — Redis 조건부 검토

- 사용자 결정대로 논의 전 Redis를 도입하지 않는다.
- 다음: 사용자가 논의를 재개하거나 측정된 도입 조건을 승인할 때 대안·비용·운영 기준을 검토한다.

## 종료 규칙

- `Closes/Fixes/Resolves #...`가 `develop` 병합으로 자동 종료되지 않으면, exact PR SHA의 `verify`, acceptance criteria, merge 상태를 확인하고 수동 종료 근거를 Issue에 남긴다.
- 운영 수용, staging 검증, 측정 증거 또는 사용자 결정이 빠진 Issue는 완료로 간주하지 않는다.
- Redis 도입과 production 배포를 추론하지 않는다. 운영 변경은 Git Flow 및 `onmaru-production-deploy` 절차를 따른다.
