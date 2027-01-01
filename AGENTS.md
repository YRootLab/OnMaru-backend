# OnMaru Backend Agent Guide

## Project Context

- Project: OnMaru backend.
- Current repository shape: documentation-first backend repository with initial Spring Boot and FastAPI runtime scaffolds.
- User-selected stack (2026-09-09): Java/Spring Boot for business APIs and Python/FastAPI for AI. Older Node.js guidance is historical.
- Architecture planning entry point: `docs/planning/README.md`. Recommendations remain proposals until the corresponding decision is approved.
- Canonical backend references:
  - `docs/backend_schema_design_guide.md`
  - `docs/specs`
  - `docs/database/schema.md`
  - `docs/api/**`
  - `docs/decisions/**`
- Treat frontend specs in `docs/specs` as required backend input because they include FE contracts, wireframes, class diagrams, and backend requirements.

## Language Policy

- Use Korean by default for Pull Request titles and bodies, GitHub Issue descriptions, review summaries, work logs, and project documentation.
- Keep explanations natural and readable in Korean instead of translating word-for-word from English templates.
- English is allowed for Conventional Commit types such as `feat`, `fix`, and `docs`, as well as technical keywords, skill names, library/product names, code identifiers, commands, API fields, and standards terminology.
- Conventional Commit subjects may be written in Korean after the English type and optional scope, for example `feat(api): 장소 조회 API 구현`.
- Existing historical English documents do not need bulk translation unless the current task materially edits them.

## Source Of Truth

- GitHub Issues are the Source of Truth for triaged, actionable work.
- Before starting non-trivial work, search existing open and closed Issues. If no suitable Issue exists, create one with context, proposed change, and acceptance criteria before branching.
- Keep `project-roadmap.md` limited to long-term vision and milestone-level goals.
- Use `handoff.md` for current-session continuity and immediate restart context.
- Use `improvements.md` for untriaged follow-up ideas.
- Do not treat `handoff.md` or `improvements.md` as a permanent backlog.
- During triage, keep a local note, link it to an existing Issue, promote it to a new Issue, or remove it only when completion is verified.
- Every PR must reference its related Issue. Use auto-close keywords only when merging that PR should actually close the Issue.
- Before closing an Issue, verify its acceptance criteria and merge state.
- GitHub auto-close is not sufficient under this Git Flow. The repository default branch is `master`, while normal work PRs merge into `develop`; `Closes #...` may not close Issues until the change reaches the default branch.
- After a PR into `develop` is merged, explicitly check related Issues with `gh issue view <number> --json state` if the post-merge workflow did not run or did not close them. Close manually only when the acceptance criteria, merged PR, and verification commands all match.
- When closing manually, leave a comment that names the merged PR, explains why auto-close did not apply, and records the verification commands.
- Prefer the post-merge Issue Reconcile workflow for this check. It may close only still-open Issues referenced by `Closes/Fixes/Resolves #...` after the PR has actually merged into `develop`, and it must leave a comment explaining the `develop` versus `master` auto-close limitation.

## Work Logs And Cleanup

- Work branches should include the related Issue number as `feature/<issue-number>-short-name`, `fix/<issue-number>-short-name`, `docs/<issue-number>-short-name`, or `hotfix/<issue-number>-short-name`.
- Use `node scripts/print-branch-issue.mjs` to parse the current branch and confirm the related Issue before PR creation. Long-lived branches such as `develop`, `master`, and `release/*` intentionally print nothing.
- Immediately before creating a Pull Request, reconcile branch name, touched files, work logs, related Issues, PR body, and verification results.
- Immediately before merge, repeat cleanup because review may change scope, follow-ups, or Issue state.
- Immediately after merge, reconcile GitHub Issue state for every referenced `Closes/Fixes/Resolves #...` line. If the PR merged to `develop` and the Issue remains open, decide whether to close manually or leave it open for a later `master` release, then record the reason in the Issue comment or `handoff.md`.
- If an agent harness cannot invoke `cleaning-work-logs`, perform the equivalent scan, classification, approval, and verification manually.
- Record ad hoc user requests immediately in `handoff.md` when they affect the current session, or `improvements.md` when they are follow-up ideas.

## Git Flow Branch Policy

- Integration branch: `develop`.
- Production branch: `master` (repository default branch; the historical `main` branch was retired on 2026-09-19 — CI and Staging Deploy trigger from `master` now).
- Work branches: `feature/*`, `fix/*`, and `docs/*` merge into `develop` by Pull Request.
- Release branches: cut from the latest `develop`, receive forward changes from `develop` through a Pull Request, then merge into `master`.
- Normal release promotion is one-way: `develop` → `release/*` → `master`. Do not reverse-merge `master` or `release/*` into `develop` as part of ordinary release work.
- If `develop` advances after a release branch is cut, open a PR from `develop` into that `release/*` branch before staging or master promotion. Confirm the release branch contains the intended `origin/develop` commit range with `git log`/`git diff`.
- Production-only fixes must also be implemented or forward-ported through a separate PR into `develop`; a reverse merge is allowed only as an explicitly documented emergency exception.
- Emergency fixes: `hotfix/*` merge into `master`; forward-port the same fix to `develop` through a separate Pull Request. Reverse merge only under the documented emergency exception above.
- Direct pushes to `develop` and `master` are prohibited.
- Required CI check: `verify` from the `CI` workflow must pass before every merge.
- Work branch names must carry the Issue number and pass the branch parser contract unless the branch is a long-lived integration, production, release, or externally managed branch.
- Delete short-lived branches after merge.
- Create semantic version tags such as `v0.3.2` only from `master`.

## Release Policy

- Release mode: automated release PRs and merges are permitted. Tags and GitHub Releases remain manual.
- Release source: `master` after a successful release merge.
- Commit style: Conventional Commits as source material for maintainers to curate release notes.
- Changelog: `CHANGELOG.md`.
- Release tags: semantic version tags such as `v0.3.2`.
- Release flow: accumulate feature/fix/docs PRs in `develop`, cut `release/<version>` from `develop`, open a forward sync PR from `develop` whenever the release branch is behind, validate staging, and merge the release branch into `master`. After the `verify` CI check passes on the exact `master` commit, a maintainer manually creates the approved semantic version tag and GitHub Release with curated notes. Automation must not create or update release tags or GitHub Releases.
- 릴리스 작업 시 에이전트와 자동화는 별도의 예외 승인 없이 릴리스 브랜치를 생성하고, `develop` → `release/*` 동기화 PR과 `release/*` → `master` 릴리스 PR을 생성·갱신하고 자동 병합할 수 있다. 매번 PR 생성 또는 병합 승인을 다시 요청하지 않는다.
- 각 PR의 최신 커밋에서 필수 `verify`가 성공하고 브랜치 보호 조건을 충족한 경우에만 병합한다. `master` 병합 전 최신 `origin/develop` 포함 여부와 스테이징 검증 결과를 확인한다. 직접 푸시나 관리자 우회는 허용하지 않는다.
- Release version policy: the release PR must use the next patch version after the highest existing semantic tag unless an explicitly approved major/minor release decision is recorded. CI validates `release/vX.Y.Z` against the latest tag; historical tag gaps are not backfilled.
- Release workflows must use least-privilege permissions and concurrency controls.
- Generated artifacts must be rebuilt and verified before release when the project starts generating code, schema, SDKs, or bundles.
- CI must pass before any tag or GitHub Release is created; create both from the exact verified `master` commit.

## GitHub Controls

- Require Pull Requests before merging to `develop` and `master`.
- Require the `verify` CI status check.
- Do not require a minimum number of approving reviews.
- Restrict force pushes and protected branch deletion.
- The repository was switched from private to public (2026-09-19). The active `Protect Git Flow Branches` Ruleset applies to `develop`, `master`, and `release/*`, requiring pull requests, the `verify` status check, branch deletion protection, and force-push prevention. Ruleset bypass is disabled, and approving reviews are not required. Issue #252 tracks the configuration and verification.

## Project Harness Lifecycle

- Keep `README.md` for product overview and local setup, `project-roadmap.md` for durable vision and milestones, GitHub Issues for executable work, PRs for reviewed changes, and `handoff.md`/`improvements.md` for local capture only.
- Use `handoff.md` for active session restart context: branch, Issue, touched files, verification, next step, and open risk.
- Use `improvements.md` for vague or untriaged follow-up ideas. During cleanup, classify each item as local keep, existing Issue link, new Issue promotion, or verified completion removal.
- Do not copy operating rules into `CODEX.md`, `CLAUDE.md`, `GEMINI.md`, or `CLINE.md`; those files should remain thin pointers to `AGENTS.md`.

## Repository-local Skills

- Discover project-owned skills under the repository root `skills/` directory when a request matches their description.
- Read the complete matching `SKILL.md` before acting, and resolve its relative scripts and resources from that skill directory.
- Treat `skills/<skill-name>/` as the single canonical source. Do not create or consume duplicate copies or symlinks under `.agents/skills`.

## Architecture Decisions

- Use ADRs under `docs/decisions` for long-lived structural decisions.
- Do not put routine implementation details, commit-level rationale, or temporary task notes in ADRs.
- Before a planning-stage architecture decision, inspect existing docs, specs, code, workflows, and related ADRs.
- Separate observed facts, assumptions, recommendation, rejected options, and validation signals.
- Prefer modular monolith boundaries until ownership, scaling, deployment, reliability, or regulatory constraints justify service extraction.

## Backend Design Rules

- Start backend design from `docs/backend_schema_design_guide.md` and `docs/specs`.
- Preserve FE/BE traceability from `docs/specs/traceability/fe-be-traceability-matrix.md` when defining APIs, persistence, and sync jobs.
- Model database access, authentication, and secret boundaries explicitly. PostgreSQL is the current recommendation; Supabase hosting/Auth is not yet selected. If selected, specify RLS and service-role isolation.
- External API integrations must define timeout, retry, rate-limit, idempotency, pagination, response validation, and sync observability behavior.
- Schema changes must update `docs/database/schema.md` or a successor database design document in the same PR.

## Verification

- Run repository-specific verification before claiming completion.
- Until CI Issue #69 is implemented, use the CI workflow's documentation and repository hygiene checks plus local Gradle and Python verification as the baseline.
- Expand CI with lint, typecheck, tests, migration validation, and OpenAPI/schema validation through Issue #69 now that the backend application scaffold exists.
