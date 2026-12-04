# Spring plan/execute 계약 provenance

`SafeQueryRequest.schema.json`, `PlanProposal.schema.json`, `ApprovedQueryPlan.schema.json`은 AI Engine commit [`6db985459e8aecea7dc918c273998fc89202528c`](https://github.com/YRootLab/onmaru-ai-engine/tree/6db985459e8aecea7dc918c273998fc89202528c/src/onmaru_ai/contracts/schemas)의 원본 schema다. Java fixture는 같은 commit의 `tests/contracts/fixtures/accepted-safe-query.json`, `accepted-plan-sql_only.json`, `accepted-plan-hybrid.json`을 `apps/spring-api/src/test/resources/ai-plan-execute/`에 보관한다.

Schema는 shape를, `DefaultPlanAuthorityGate`는 run/version/hash/filter authority 불변식을 검증한다. `planHash`는 원본 `contracts/validation.py::compute_plan_hash`와 같은 알고리즘을 쓴다. `planHash`와 `semanticQuery`를 제외하고 `semanticQueryHash`를 추가한 camelCase JSON을 key 순서로 재귀 정렬한다. JSON은 공백 없이 UTF-8로 직렬화하며 한글을 Unicode escape로 바꾸지 않는다. 그 결과의 SHA-256을 `sha256:` prefix로 표현한다.

`null` filter는 해당 축 제한 없음이고 `[]`는 결과 없음이다. 이를 서로 변환하면 권한 확장이 발생할 수 있으므로 그대로 보존한다.

## Rollout

`ONMARU_AI_PLAN_EXECUTE_ENABLED` / `onmaru.ai.plan-execute-enabled` 기본값은 `false`다. OFF에서는 기존 `HttpAiProposalClient`를 유지한다. ON은 다음 production bean을 모두 요구하며 누락하면 startup이 실패한다.

- `SafeQueryFactory`: safe query와 서버 소유 confirmed context/authority bounds를 제공한다.
- `CurrentVersions`: corpus/config/dictionary/revocation의 현재 권위 값이다. 임의 상수를 주입하지 않는다.
- `ApprovedBindingStore`: callback 전에 승인 run/plan을 내구 저장한다 (#809).
- `QueryGrantIssuer`: SQL route용 opaque grant를 발급한다 (#810).
- `ProgressCapabilityIssuer`: run/plan-bound callback capability를 발급한다 (#809).
- `ExecutionResultMapper`: AI artifact를 공개 자격 재검증 후 authoritative Snapshot으로 변환한다 (#811).

#808은 위 port에 permissive production default를 제공하지 않는다. #809/#810/#811 완료 전에는 flag를 활성화하지 않는다. `PlanExecuteAiProposalClient`의 process-local run reservation은 재실행을 제한하는 보조 장치이며 durable exactly-once 보장이 아니다. 10,000개 reservation이 차면 fail-closed하며 durable lifecycle과 배포 coordination은 후속 작업에서 다룬다.

새 plan/execute 경로는 raw text delta를 브라우저에 발행하지 않는다. 결과 publication과 Snapshot 저장은 Spring mapper/worker가 소유한다. clarification plan은 현재 기본 탐색 fallback으로 종료하며 공개 clarification renderer 연결은 별도 후속 작업이다.

## #892 optional 진단 확장

기존 권한 schema/fixture 기준은 유지하고 AI [#120 / PR #136](https://github.com/YRootLab/onmaru-ai-engine/pull/136), commit `9c686c3377a6ce864e16b880b2fdceba637754ff`의 `stepSummary`/`failureCode`를 PlanProposal에 optional로 추가한다. execute result의 같은 두 필드도 Java wire boundary에서 수용한다. `planHash` 계산에서는 AI #120과 동일하게 두 진단 필드를 제외한다. 두 필드의 부재는 기존 동작과 호환된다. 계획 v2의 non-null steps는 여전히 거부하며 #898에서 별도로 처리한다.

단계 요약은 개인정보 없는 코드/boolean/카운트/지연 projection만 저장한다. 알 수 없는 코드·slot·카운터 키는 `OTHER`로 정규화하며 AI versions 하위의 임의 문자열은 버리고 BE가 확인한 버전을 사용한다. 카운터/지연은 32개 이하, 슬롯은 32개 이하, 카운트는 0–1,000,000, 지연은 finite 0–300,000ms로 제한한다. 이는 권한 검증을 완화하지 않으며 진단 JSON을 공개 응답으로 노출하지 않는다.

진단 전용 metadata가 이 제한을 위반하면 두 진단 필드만 버리고 고정 stage 로그를 남긴다. 본래 plan/execute JSON·크기·중복키·권한/hash/버전 검증은 유지하며 이 fail-open에 포함하지 않는다. 원문 fallback 또는 임의 metadata 저장은 하지 않는다.

## #898 계획 v2 단계 권한 경계

BE는 `PlanProposal.steps[]`를 선택적으로 읽고 `ONMARU_ENABLE_PLAN_V2`가 `true`일 때만 실행 권한 검증을 수행한다. 기본값은 `false`이며, 비활성화 상태에서는 v1 계획과 `steps: null`만 허용한다. 활성화 시 단계는 최대 4개, 도구는 `resolve_place`·`search_places`·`similar_places`·`nearby`·`get_place_facts` 중 하나여야 하고, `step-N` 식별자·선행 단계·원 요청과 동일한 `filterHash`·1..50 후보 상한을 검증한다. `planHash`와 `versions` 검증은 기존 authority gate를 그대로 사용한다.

이 구현은 단계 도구를 실행하지 않고 AI #133/PR149의 wire 계약에 대한 BE 권한 경계만 제공한다. #895 grounding 메타데이터와는 별도 패키지·변경 집합이다.

## #895 근거 등급 계약

`EvidenceSet.schema.json`과 `ValidatedProposal.schema.json`은 AI develop commit [`047d83be3ce7b2eb1f8f5e7056ecdee8c70e832d`](https://github.com/YRootLab/onmaru-ai-engine/tree/047d83be3ce7b2eb1f8f5e7056ecdee8c70e832d/src/onmaru_ai/contracts/schemas)에서 고정했다. tier 도입은 [AI#128 / PR143](https://github.com/YRootLab/onmaru-ai-engine/pull/143), merge `b380fea569c57ae7683a5c882d7b6ae8cebb22d8`다. 등급 산정/verified fact의 exact text·kind·support_type 정책은 AI generation validator의 책임이다. BE는 기존 run/hash/version/filter/public eligibility/근거 allowlist와 명시 tier의 참조별 상한(A<B<C)을 검사하며, 출처 본문/의미의 진위를 독립 인증하지 않는다.

AI schema의 optional tier에는 default C annotation이 있지만 BE는 transported legacy payload의 **누락 tier를 C로 보충하지 않는다**. 누락은 nullable metadata로 보존하고, 명시 tier가 있으면 enum과 각 참조의 명시 지원 상한을 검사한다. 복수 참조는 가장 약한 명시 등급보다 승격할 수 없다. 명시 claim tier와 누락 evidence tier의 혼합은 승격 근거가 없어 거부하며, 둘 다 없는 legacy는 기존 이유/출력을 유지한다. source/claim A에서는 FACT만 허용하지만 내부 CANONICAL_VALUE/support_type이 wire에 없으므로 이것이 위치·분류 의미 독립검증은 아니다. B의 역사/관계 배제도 wire의 claim kind만으로 독립 판정하지 않는다. 문자열 semantic heuristic을 넣지 않는다.

publication metadata는 `verificationScope=STRUCTURAL_ONLY`, `reportedSources` 명칭을 사용한다. `NOT_REPORTED` + `[]`는 보고 부재이며 확인된 빈목록/모든 조건 충족이 아니다. `REPORTED` + `[]`는 AI가 명시한 빈 조건 집합으로 구분한다. BE는 nullable enum/형식·소유권·개인정보 상한만 검증하고 support type 의미나 출처 진위를 독립 인증하지 않는다. legacy tier 누락은 null로 보존하며, supportType/unverifiedConditions는 기존 JSONB·응답 경계에 additive하게 저장하고 정규화 migration은 추가하지 않는다.
