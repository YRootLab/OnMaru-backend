# OnMaru Backend

OnMaru는 비즈니스 API를 담당하는 Java/Spring Boot 애플리케이션과 AI 처리를 담당하는 Python/FastAPI 애플리케이션을 분리해 운영한다. 현재 저장소에는 두 애플리케이션의 실행·테스트 기반과 백엔드 설계 문서가 있다.

## 준비된 개발 환경

| 영역 | 고정 버전 또는 도구 | 위치 |
|---|---|---|
| Java | Java Toolchain 21 | `build.gradle.kts` |
| Spring | Spring Boot 4.1.1 | `gradle/libs.versions.toml` |
| Gradle | Wrapper 9.7.1 | `gradle/wrapper/gradle-wrapper.properties` |
| Python | CPython 3.12 계열 | `ai/.python-version`, `ai/pyproject.toml` |
| Python package | uv와 `uv.lock` | `ai/` |

Gradle은 전역 설치가 필요하지 않다. Python 환경 생성에는 [`uv`](https://docs.astral.sh/uv/getting-started/installation/)가 필요하다.

## 처음 한 번 실행

인터넷이 되는 환경에서 다음 명령으로 빌드 도구와 현재 scaffold 의존성을 받는다.

```bash
./gradlew --no-daemon check

cd ai
uv sync --frozen --all-groups
uv run ruff check .
uv run mypy src tests
uv run pytest
```

이 명령은 Gradle 캐시와 uv 캐시, `ai/.venv`를 현재 장비에 만든다. 캐시와 가상환경은 Git에 커밋하지 않는다.

## 서버 실행

Spring API:

```bash
./gradlew :apps:spring-api:bootRun
curl http://localhost:8080/actuator/health
```

FastAPI AI 서비스:

```bash
cd ai
uv run uvicorn onmaru_ai.main:app --reload --port 8001
curl http://localhost:8001/health
curl http://localhost:8001/ready
```

두 서비스는 현재 DB 자격 증명이나 외부 API 키 없이 실행된다.

## 같은 장비에서 오프라인 검증

온라인 검증을 한 번 완료한 뒤에는 다음 명령으로 캐시에 필요한 항목이 모두 있는지 확인할 수 있다.

```bash
./gradlew --offline --no-daemon check

cd ai
UV_OFFLINE=1 uv sync --frozen --all-groups
UV_OFFLINE=1 uv run ruff check .
UV_OFFLINE=1 uv run mypy src tests
UV_OFFLINE=1 uv run pytest
```

오프라인 보장은 **같은 장비와 사용자 계정의 예열된 캐시**를 전제로 한다. 다른 노트북으로 Git 저장소만 옮기면 캐시가 함께 이동하지 않으므로 인터넷 연결 상태에서 최초 실행을 다시 해야 한다. 후속 Issue에서 새 라이브러리를 추가할 때도 온라인 `check` 또는 `uv sync`를 먼저 실행해야 한다.

## CI 관측과 Pipeline Benchmark

이 구성은 서로 다른 두 작업을 분리한다. 일반 CI는 실행 증거 artifact만 보존한다. **CI Observability**의 수집·OTLP export는 CI execution-plan/toolchain 변경으로 시작한 Module Benchmark 뒤에 자동 실행되며, 일반 CI run은 사용자가 workflow_dispatch로 지정해 요청할 때만 처리한다. **Module Benchmark**는 CI workflow, selector/compiler, benchmark catalog, Gradle build logic/toolchain이 develop에서 바뀔 때만 자동 실행하고 수동 dispatch도 지원한다. 애플리케이션·테스트 코드만 바뀐 경우 benchmark는 돌지 않는다. Pipeline Benchmark는 설정 변경 전후를 baseline 3회와 candidate 3회로 통제해 비교하는 별도 수동 실험이다. 관측·benchmark 결과는 CI 검증 개선이나 필수 CI 통과를 대신하지 않으며, export 실패도 원래 CI 판정을 바꾸지 않는다.

```mermaid
flowchart LR
    A[GitHub Actions CI 완료] --> B[CI evidence artifact]
    M[수동 또는 주간 Module Benchmark] --> N[선택적 Observability 수집·export]
    N --> C[OTel Collector]
    C --> D[Prometheus · Tempo]
    D --> E[Grafana dashboard]

    F[Skill 기본 dry-run] --> G{명시적 dispatch 승인?}
    G -- 아니요 --> H[조건과 예상 실행만 확인]
    G -- 예 --> I[baseline 3회 + candidate 3회]
    I --> J[manifest · attestation 검증]
    J --> K[Toolkit wait · compare]
    K --> L[Markdown · JSON 결과]
```

일상 CI 경로에서는 GitHub Actions가 안전한 manifest를 만들고, 별도의 신뢰된 후처리가 OTLP로 보낸다. 로컬에서는 **Collector → Prometheus·Tempo → Grafana** 순서로 흘러가며, Grafana에서 workflow/job/module 시간과 성공·실패 trace를 함께 본다. 실제 실험은 `skills/onmaru-ci-benchmark-experiment/`가 고정 Toolkit CLI를 호출한다. 기본 동작은 언제나 dry-run이고, 현재 요청에서 실제 실행을 명시한 경우에만 여섯 개의 독립 run을 dispatch한다. 실험의 최종 개선 판정은 dashboard가 아니라 검증된 manifest를 읽은 Toolkit의 Markdown/JSON 결과가 정본이다.

### Docker가 필요한 이유와 설치 범위

Docker는 Spring 또는 FastAPI를 이 절차에서 컨테이너로 실행하기 위한 것이 아니다. 로컬 관측 환경에 필요한 Collector, Prometheus, Tempo, Grafana 네 서비스를 같은 버전과 설정으로 한 번에 띄우고 깨끗하게 제거하기 위해 사용한다.

| 하려는 일 | 필요한 것 | 별도 설치 여부 |
| --- | --- | --- |
| 문서 확인, Skill dry-run | Python 3.9+, `git`, 인증된 `gh`, 고정 Toolkit CLI | Docker 불필요 |
| 로컬 dashboard와 synthetic smoke | Docker Engine, Docker Compose v2, Python 3.9+ | Grafana, Prometheus, Tempo, OpenTelemetry Collector를 따로 설치할 필요는 없다 |
| 실제 GitHub benchmark | 위 CLI와 `gh`, clean하고 push된 `feature/*` branch | 로컬 Docker 불필요 |
| Grafana Cloud 전송 | 승인된 Cloud tenant와 GitHub environment secret | 선택 사항이며 로컬 확인에는 불필요 |

macOS에서는 Docker Desktop 하나가 Engine과 Compose v2를 함께 제공한다. Compose stack은 Toolkit 저장소 안의 고정 image와 설정을 사용하며 실제 OnMaru 데이터나 Cloud credential을 요구하지 않는다. 종료할 때 volume까지 내리면 local synthetic 데이터도 삭제된다.

### 로컬 대시보드 실행

관측 stack은 OnMaruBE가 아니라 별도 [OnMaru Backend CI Toolkit](https://github.com/YRootLab/OnMaru-backend-ci-toolkit)에 있다. 처음 한 번 Toolkit을 내려받아 검증된 커밋에 고정한 뒤, **Toolkit 디렉터리에서** 실행한다.

```bash
git clone https://github.com/YRootLab/OnMaru-backend-ci-toolkit.git ../OnMaru-backend-ci-toolkit
git -C ../OnMaru-backend-ci-toolkit checkout 7ecbb89aae771604d9c1c532cf123f239e279110
cd ../OnMaru-backend-ci-toolkit

bash scripts/verify_toolkit.sh
python3 scripts/build_ci_dashboard.py --check
docker compose -f observability/local/compose.yaml up --build -d --wait --wait-timeout 180
python3 scripts/local_observability_smoke.py --health-only
PYTHONPATH=src python3 scripts/ci_dashboard_smoke.py --timeout 45
```

정상 기동 후에는 다음 위치에서 직접 확인한다.

- Grafana CI dashboard: <http://127.0.0.1:3000/d/toolkit-ci-benchmark>
- Prometheus query UI: <http://127.0.0.1:9090>
- Tempo trace: Grafana의 **Explore**에서 `local-tempo` datasource 선택

Collector 뒤쪽 장애와 복구까지 점검하려면 Toolkit 디렉터리에서 아래 smoke를 추가 실행한다. 이 명령은 이 Compose 프로젝트의 Tempo만 잠시 멈췄다가 복구한다.

```bash
PYTHONPATH=src python3 scripts/collector_outage_smoke.py --exercise-outage
PYTHONPATH=src python3 scripts/ci_dashboard_smoke.py --timeout 45
```

확인이 끝나면 disposable stack을 제거한다.

```bash
docker compose -f observability/local/compose.yaml down --volumes --remove-orphans
```

### Benchmark Skill 실행

Toolkit CLI는 실행 파일의 설치 출처와 commit까지 검사하므로 임의 버전 대신 아래 고정 commit을 설치한다. 시스템 Python을 오염시키지 않도록 임시 가상환경을 사용하는 예시다.

```bash
python3 -m venv /tmp/onmaru-pipeline-toolkit
/tmp/onmaru-pipeline-toolkit/bin/pip install \
  'git+https://github.com/YRootLab/OnMaru-backend-ci-toolkit.git@7ecbb89aae771604d9c1c532cf123f239e279110'
export ONMARU_PIPELINE_TOOLKIT_BIN=/tmp/onmaru-pipeline-toolkit/bin/pipeline-toolkit
export ONMARU_PIPELINE_TOOLKIT_REF=7ecbb89aae771604d9c1c532cf123f239e279110
```

이제 OnMaruBE 저장소 루트로 돌아와 먼저 dry-run한다. 인자를 생략해도 dry-run이 기본이다.

```bash
python3 skills/onmaru-ci-benchmark-experiment/scripts/run_experiment.py \
  --scope ci \
  --reason 'Gradle worker 비교'
```

dry-run은 branch, remote SHA, workflow, gate, baseline/candidate를 확인할 뿐 GitHub run을 만들지 않는다. 후보 branch는 clean하고 remote에 push된 `feature/*`여야 한다. 실제 실행은 사용자가 현재 작업에서 명시적으로 요청한 때에만 다음처럼 승인 flag를 붙인다.

```bash
python3 skills/onmaru-ci-benchmark-experiment/scripts/run_experiment.py dispatch \
  --authorize-dispatch \
  --scope ci \
  --reason 'Gradle worker 비교' \
  > /tmp/onmaru-experiment-receipt.json

python3 skills/onmaru-ci-benchmark-experiment/scripts/run_experiment.py wait \
  --receipt /tmp/onmaru-experiment-receipt.json \
  > /tmp/onmaru-experiment-result.json

# result의 collection 객체를 /tmp/onmaru-experiment-collection.json으로 저장한 뒤 재계산한다.
python3 skills/onmaru-ci-benchmark-experiment/scripts/run_experiment.py compare \
  --input /tmp/onmaru-experiment-collection.json \
  --format markdown
```

Dispatch 응답이 유실되거나 상태가 모호하면 이미 실행됐을 수 있으므로 **재-dispatch하지 않는다**. Receipt의 exact run/attempt와 GitHub Actions를 확인한다. 현재 workflow가 기본 브랜치에 없거나 integration gate가 닫혀 있지 않으면 실제 dispatch는 정상적으로 거부되며, dry-run 결과에 해결할 조건이 표시된다.

### 개선율을 읽는 방법

비교값은 같은 source, test plan, runner 조건과 측정 경계에서 얻은 **baseline 3회와 candidate 3회**의 whole-workflow 시간을 사용한다.

`개선율 = (baseline 중앙값 - candidate 중앙값) / baseline 중앙값 × 100`

위 사람이 읽는 개선율은 양수면 단축, 음수면 회귀다. Toolkit JSON의 `relative_delta`는 반대로 `(candidate - baseline) / baseline`이므로 음수면 단축이다. 중앙값만 쓰지 말고 여섯 개의 개별 값, 범위, 실패율, queue 조건도 함께 남긴다. 과거 serial whole-workflow 470초와 critical-path 411.62초처럼 측정 경계가 다른 값은 12.42% 개선으로 주장하지 않는다. 2026-10-05의 실제 3+3 결과는 [`CI Gradle profile 3+3 실측`](docs/reports/2026-10-05-ci-performance-measurement.md)에 있다. 상세 보안·증적 계약은 [`docs/benchmark/README.md`](docs/benchmark/README.md), 대시보드와 Cloud 운영 절차는 [`docs/operations/release-evidence/ci-observability.md`](docs/operations/release-evidence/ci-observability.md)를 참고한다.

Release 사이의 module 성능은 일반 PR 실험과 분리한다. 각 tag에서 `Module Benchmark`를
서로 다른 run으로 3회씩 실행하고 검토된 `release-module-evidence.json`을 각 Release에
올린 다음, 고정 Toolkit adapter로 비교한다. 15% 초과 회귀는 자동 통과하지 않고
`benchmark-promotion` 승인 검토로 보낸다. v0.3.38 → v0.3.39 실제 결과와 복사 가능한 명령은
[`release module 3+3 실측`](docs/reports/2026-10-05-release-module-benchmark.md)에 있다.

채택한 `2 workers / Gradle build cache disabled` profile은 required Java CI뿐 아니라 Spring
Docker `bootJar`와 deploy/release migration rehearsal에도 opt-in으로 적용한다. 이때
`actions/setup-java` dependency cache, Docker의 Gradle cache mount와 GHA BuildKit layer cache는
유지된다. 즉 모든 cache를 끄는 구성이 아니며, task output을 재사용하는 Gradle build cache만
disabled다. 이번 3+3은 worker와 task-output cache를 동시에 바꾼 실험이므로 CD 단독 개선율을
주장하지 않고, 다음 측정에서는 두 축을 분리한다.

## 환경 분리 및 프로파일 전환 가이드 (Local, Develop, Production)

> **💡 iOS 개발 경험이 있는 분들을 위한 매핑 가이드**
> - **iOS Scheme / Target / Build Configuration (Debug, Staging, Release)** ➡️ Spring Boot의 **`SPRING_PROFILES_ACTIVE`** (`local`, `develop`, `production`) 및 Python의 **`ONMARU_ENV`**
> - **`Secrets.xcconfig` / Plist / Keychain** ➡️ 환경변수(`ONMARU_SECRET_*`) 및 `.env.local`

| 환경 (Stage) | Spring Profile | Secrets Source | DB / 외부 API 동작 | 용도 |
|---|---|---|---|---|
| **Local (기본)** | `local` (default) | `fake` (Mock) | 인메모리 DB, 가짜 외부 API 키로도 오프라인 빌드/테스트 100% 통과 | 로컬 빠른 개발 및 단위/통합 테스트 |
| **Develop** | `develop` | `ENVIRONMENT` | 온디맨드 Lightsail 스테이징 DB, 한국관광공사/Odii/Gemini 테스트 키 연동 | PR 검증 및 개발 서버 |
| **Production** | `production` | `ENVIRONMENT` | AWS Lightsail PostgreSQL/PostGIS, 실전 공공데이터/Gemini API, 자동 동기화 활성화 | 실제 서비스 운영 배포 (Lightsail) |

### 1. 프로파일별 실행 방법

```bash
# 1) 로컬 개발 (외부 키 없이 빠른 실행)
./gradlew :apps:spring-api:bootRun

# 2) 개발/스테이징 환경 실행 (로컬 환경변수 또는 .env.local 주입)
SPRING_PROFILES_ACTIVE=develop ./gradlew :apps:spring-api:bootRun

# 3) 프로덕션 환경 실행 (AWS Lightsail 컨테이너 환경)
SPRING_PROFILES_ACTIVE=production \
ONMARU_SECRETS_SOURCE=ENVIRONMENT \
./gradlew :apps:spring-api:bootRun
```

Render와 Neon을 운영 환경으로 설명하는 이전 문서는 마이그레이션 이력 보존용 deprecated 자료다. 현재 배포·복구 절차는 [`infra/lightsail/README.md`](infra/lightsail/README.md)를 기준으로 한다.

### 2. 필수 환경변수 목록 (Production / Develop)

| 환경변수 | 설명 |
|---|---|
| `SPRING_PROFILES_ACTIVE` | 활성 프로파일 (`production`, `develop`, `local`) |
| `ONMARU_SECRETS_SOURCE` | 시크릿 소스 (`ENVIRONMENT` 또는 `fake`) |
| `ONMARU_SECRET_ODII_SERVICE_KEY_CURRENT` | 한국관광공사 소리마루(Odii) 오디오 가이드 서비스키 |
| `ONMARU_SECRET_TOURAPI_SERVICE_KEY_CURRENT` | 한국관광공사 TourAPI 국문관광정보 서비스키 |
| `ONMARU_SECRET_GEMINI_API_KEY_CURRENT` | Google Gemini AI API 키 |
| `ONMARU_SECRET_OAUTH_CLIENT_SECRET_CURRENT` | 쿠키 세션 및 카카오 OAuth 서명 비밀키 |
| `ONMARU_SECRET_OTLP_EXPORTER_TOKEN_CURRENT` | 관측성(OTel) 메트릭 전송 토큰 |
| `ONMARU_SECRET_MODERATION_OPERATOR_TOKEN_CURRENT` | 관리자/운영자 API 인증 토큰 (`Bearer` 방식) |
| `ONMARU_DB_URL` | 환경별 PostgreSQL 접속 JDBC URL |
| `ONMARU_DB_RUNTIME_USER` / `PASSWORD` | DB 접속 계정 및 비밀번호 |

## 문서

백엔드 기획과 구현 기준은 [`docs/README.md`](docs/README.md)에서 시작한다. Spring 실행 세부사항은 [`apps/spring-api/README.md`](apps/spring-api/README.md), FastAPI 실행 세부사항은 [`ai/README.md`](ai/README.md)를 참고한다.
