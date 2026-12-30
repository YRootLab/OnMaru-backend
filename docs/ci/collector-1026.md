# Gradle 수집기 반복 실험과 Spring 웹 테스트 검토 (#1026)

기준 9093b49645c06d4cc0bb3f1eaf76922450f1de3b, macOS OpenJDK 21.0.2, Gradle 9.7.1. 동일 로컬 호스트에서 실행 전 [계획과 실행기](collector-1026.py)를 고정했다. 의존성을 미리 받은 전용 체크아웃에서 `python3 docs/ci/collector-1026.py`로 재현한다. 기존 이벤트 파일을 지우므로 다른 빌드와 같은 작업 디렉터리를 쓰지 않는다.

## 통제한 범위

catalog:test 전체를 실행했다. 빌드 캐시는 끄고 의존성은 오프라인으로 고정했다. 매 쌍의 첫 실행은 새 프로젝트 캐시 디렉터리를 사용하고 두 번째는 공유했다. 컴파일 산출물과 데몬은 유지했다. cold와 warm은 Configuration Cache에 한한다. off/on/on/off/off/on 순서다. [12개 원자료](collector-1026.jsonl)에 제외 없이 실행 시간, 프로젝트 구성 캐시 및 루트 이벤트 산출물 바이트, JUnit 클래스·이름·건너뜀 SHA-256을 기록했다.

|조건|off 중앙값(초)|on 중앙값(초)|on − off|off / on 합계(로컬 분)|
|---|---:|---:|---:|---:|
|저장|9.703|5.797|−3.906|0.414 / 0.530|
|재사용|2.941|4.759|+1.818|0.155 / 0.280|

모두 99건 실행, 건너뜀 0, 동일 digest. 6회 저장과 6회 재사용을 확인했다. on에서 재사용 시에도 이벤트 파일이 생성됐다. warm의 3% 예산은 약 0.088초로 관측 차이가 이를 넘었다. on 저장 20.295초도 포함했다. 동시 작업에 따른 부하 변동이 크고 전체 workflow 실험이 아니므로 3%와 15초 중 작은 값이라는 전체 예산 충족 여부는 미확정이다. 기본값 false를 유지한다.

## 실제 PR 관측

[CI 52787485389, attempt 1](https://github.com/YRootLab/OnMaru-backend/actions/runs/52787485389) 3794cf30, 성공. 생성부터 종료까지 220초, 작업별 시작부터 종료 합계 550초(9.17 러너 분), GitHub artifacts 12,118바이트. GitHub run/jobs/artifacts 응답 기준이다. 실행별 캐시 바이트는 제공되지 않아 미측정이다. 이 값은 위 통제 실험에서 제외했다. 전체 CI에서 각 조건을 반복하여 부하와 캐시 총량을 검증하기 전에는 성능 승격을 보류한다.

## Spring 웹 테스트

[46개 @SpringBootTest 소스 목록](spring-1026.csv)은 apps/spring-api/src/test에서 소스별 MockMvc, DirtiesContext 및 선언된 Test·ParameterizedTest 개수를 집계했다. 실제 파라미터별 실행 수와 다를 수 있다. 전환한 테스트는 없다.

- ERROR · ApiErrorContractTests의 검증 실패, 커서, 멱등성별 상태 코드와 오류 본문, 요청 ID는 실제 advice와 필터 등록을 확인한다. 독립 MVC 설정만으로 등록 누락을 잡을 수 없어 유지한다.
- FILTER · CorrelationFilterTests는 실제 필터 체인의 요청 및 응답 헤더 전달을 확인한다. 직접 등록한 필터로 대체하면 자동 등록 누락이 가려져 유지한다.
- HOME · HomeWebBoundaryTests는 호환 경로와 주간 선택 수, 게시 순위, 카테고리 필터를 함께 확인한다. 서비스 mock은 게시 데이터와 정렬 회귀를 확인할 수 없어 유지한다.
- WIRING은 MockMvc를 쓰지 않아 우선 HTTP slice 비교에서 제외했다. FULL은 나머지 전체 컨텍스트 테스트로, 이 표본에 포함된 catalog 모듈의 테스트가 아니어서 비용 절감 효과를 판정하지 않았다. 전체 회귀 동등성은 주장하지 않는다.

## Toolkit 연계

확인 시점 [#150](https://github.com/YRootLab/OnMaru-backend-ci-toolkit/issues/150), [#151](https://github.com/YRootLab/OnMaru-backend-ci-toolkit/issues/151) 모두 열려 있다. [고정 ref 및 소비자 계약](toolkit-contract-upgrade.md)에 따라 카탈로그 drift와 문서 정책은 이 저장소에서 검증하고, 혼합 미등록 경로는 전체 테스트로 되돌린다. 이 실험에서 Toolkit 버전이나 필수 검사를 바꾸지 않았다.
