# Codebase Context & References

## 저장소 조사 [확인됨]

- `.github/workflows/ci.yml`: workflow identity, selector, affected plan execution, full fallback, verify.
- `scripts/ci/select-ci-checks.mjs`: 큰 check 그룹 선택. 모듈별 test selection은 하지 않는다.
- `scripts/ci/verify-required-checks.mjs`: 선택/실행 결과를 확인하는 required verdict.
- `scripts/test/ci-hybrid-checks.test.mjs`, `ci-backend-test-coverage.test.mjs`, `ci-run-collector.test.mjs`: 계약 검증 대상.
- `scripts/benchmark/ci-run-collector.mjs`: `verify` job으로 run aggregator 식별.
- `.github/benchmark-modules.yml`: module paths, consumer dependencies, task catalog and full-only tiers.
- `docs/planning/ci-affected-test-optimization/product-prd.md`: 기존 문제/지표/목표/측정 경계 정본 자료.

## 외부 계약

- [GitHub Actions jobs and job IDs](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-jobs)
- [Troubleshooting required status checks](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks)

외부 문서는 표시용 job name과 필수 status check 영향 검토의 배경으로만 사용한다. 저장소 ruleset의 실효성은 PR check evidence로 확인한다.
