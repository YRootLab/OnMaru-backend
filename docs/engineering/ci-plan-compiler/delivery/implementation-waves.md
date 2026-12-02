# Implementation Waves, Rollout & Rollback

## 경계

- Workflow presentation/required contract: `.github/workflows/ci.yml`, `scripts/ci/`, 관련 source contract tests.
- Module catalog/graph: `.github/benchmark-modules.yml`, Gradle settings/build logic, Toolkit interface.
- Evidence: Actions artifact, JUnit XML, benchmark collector.

## Waves

| Wave | 범위 | 의존성 | 검증/승격 |
|---|---|---|---|
| WAVE-1 | bilingual job/step naming, script/test filename rename, docs | 없음 | YAML/static checks, contract tests, required `verify` identity 유지 |
| WAVE-2 | deterministic test-plan schema, catalog coverage, shadow artifact | WAVE-1 | known/unknown/rename/delete/root-change fixtures, full plan comparison |
| WAVE-3 | dependency propagation, drift checks, failure classifications | WAVE-2 | module graph fixture; unknown/error→full |
| WAVE-4 | shadow duration/selection evidence, mismatch and false-negative review | WAVE-3 | same-SHA full regression comparisons; thresholds [미지정] |
| WAVE-5 | limited affected required rollout by change class | WAVE-4 approval | preserve `verify`; immediate revert to full suite |

현재 branch는 WAVE-1 변경 diff를 준비 중이며 PR 미생성. WAVE-2..5는 설계 제안이다.

## Rollout / rollback

처음에는 shadow-only로 운영하고 required path와 결과는 건드리지 않는다. 승격 시에도 `verify` 이름을 보존하며 선택 단계별 확대와 동일 SHA full suite 비교를 요구한다. mismatch, catalog drift, selector error, 결과 불일치가 나타나면 affected-only를 비활성화하고 전체 task set으로 복귀한다. 별도 DB migration이나 feature flag는 현재 없다.
