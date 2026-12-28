# 여행 플래너 API · #1003

통합 v0.9.2 검토안이다. 운영 Spring 서버에 배포된 API 목록과 구별한다. 이 디렉터리는 진입점이며 명세는 아래 원본에서 관리한다.

- [OpenAPI 3.1 원본](../../domains/journey/features/realtime-planner/contracts/planner-room.openapi.json) · [Swagger UI](../../domains/journey/features/realtime-planner/contracts/swagger.html)
- [검색·직접 입력 6종·사진 누락·무결과 분기·일정 저장 요청과 응답](../../domains/journey/features/realtime-planner/contracts/api-and-data-contracts.md)
- [WebSocket 메시지](../../domains/journey/features/realtime-planner/contracts/planner-room.ws.schema.json) · [플래너 DBML](../../database/modules/planner.dbml) · [관계 정의](../../database/schema.dbml)
- [전국 색인과 HTTP 검사](../../domains/journey/features/realtime-planner/evidence/national-search.md) · [TourAPI 실측과 저장 검증](../../domains/journey/features/realtime-planner/evidence/tour-gap.md)

FE는 통합 JSON에서 타입을 생성한다. planner.openapi.yaml은 일정 부분만 포함한다. 로컬 서버는 전국 검색과 단일 방의 생성·조회·마지막 방문 추가·미리보기만 실행한다. 검색 필터 네 종류와 직접 입력 여섯 종류는 구분한다. ALL은 조회 전용이다.

## #1008 · FE 전달과 Spring 로컬 확인

[FE 프롬프트와 WS 복구 규칙](../../domains/journey/features/realtime-planner/contracts/fe-handoff.md) · [이전 35개 경로 대조 및 구현 순서](../../domains/journey/features/realtime-planner/delivery/backend-1008.md)

저장소 루트에서 실행한다. 일반 bootJar에 검토 문서를 포함하지 않는다.

```sh
P=docs/domains/journey/features/realtime-planner/contracts
python3 "$P/verify_contract.py"
./gradlew :apps:spring-api:plannerContractZip
./gradlew -PplannerContract :apps:spring-api:bootRun --args='--server.address=127.0.0.1 --server.port=18083 --onmaru.secrets.source=fake --spring.docker.compose.enabled=false'
```

[계약 미리보기](http://127.0.0.1:18083/planner-contract/swagger.html)와 [실행 API](http://127.0.0.1:18083/swagger-ui/index.html)를 구분한다. FE에는 apps/spring-api/build/distributions/onmaru-planner-fe.zip을 전달한다. 주소는 실행한 컴퓨터에서만 열린다.

```sh
curl -fsS http://127.0.0.1:18083/v3/api-docs -o /tmp/onmaru-runtime.json
python3 "$P/compare_runtime.py" /tmp/onmaru-runtime.json
python3 docs/planning/map-collab/planner-draft/place_replay.py "$(pg_config --bindir)"
```

[Spring 일정 저장과 두 서버 통합 부하 시험](../../domains/journey/features/realtime-planner/evidence/spring-1008.md)

[Docker 통합 결과와 API 검증 범위](../../domains/journey/features/realtime-planner/evidence/docker-1008.md)

[온이 대화·일기와 Docker 통합 검증](../../domains/journey/features/realtime-planner/evidence/ai-1008.md)

[공통 삽화와 유료 상품 단가 검토](../../domains/journey/features/realtime-planner/diary-economics.md)

[FE 개발 시작점](../../domains/journey/features/realtime-planner/contracts/START-HERE.md) · [전체 API 색인](../../domains/journey/features/realtime-planner/contracts/api-index.md) · [출시 판단표](../../domains/journey/features/realtime-planner/delivery/release-readiness.md)
