# OnMaru 실행 DB 문서

실행 스키마의 단일 기준은 Flyway SQL과 실제 PostgreSQL 적용 결과다. [ERD](erd.md), [생성 스키마](generated/schema.md), [snapshot](generated/snapshot.json), [migration 정책](migration-policy.md)을 사용한다.

## 재생성

Java 21과 Docker가 실행 중인 로컬에서 `scripts/generate-database-docs` 한 명령을 실행한다. 임시 PostGIS 17 DB에 전체 Flyway를 적용하고 catalog만 읽어 결정적으로 생성한다. 운영 연결 문자열이나 행 데이터는 입력받지 않는다. `bash scripts/ci/database-docs-gate`는 임시 디렉터리 생성 결과와 커밋본을 비교한다.

`generated/`는 자동 생성물이고 이 README, `erd.md`, `migration-policy.md`, 기존 `schema.md`의 설계·이력 설명은 수동 문서다. migration 변경 시 generated 문서를 같은 PR에 갱신한다. CI는 문서를 자동 커밋하지 않는다.

## 역사적 설계 보존

`schema.dbml`, `overview.dbml`, `modules/`, `azimutt/`는 이전 논리 설계와 공유 자료를 원래 경로에 보존한다. 현재 실행 스키마의 source of truth로 사용하지 않는다. 과거 링크와 논리 관계의 유실을 피하기 위해 삭제·이동하지 않았다. 기존 `scripts/azimutt-export.mjs`와 `scripts/dbml2sql`은 보존 자료 재현용 도구이며 정상 실행 문서 CI의 기준이 아니다. 신규 산출물은 Flyway generator만 사용한다.
[플래너 v0.7 검색·저장 ERD](azimutt/exports/onmaru-planner-v07.pdf) · [TourAPI 비교 근거](../domains/journey/features/realtime-planner/evidence/tour-gap.md)


### #1003 공동 플래너 검토안

[플래너 모듈](modules/planner.dbml)과 [루트의 관계](schema.dbml)는 기존 V058 지도 방 6개에 방 종류·만료 정책 제안, 일정과 기록 13개, 지역 검색 2개를 함께 보여준다. 방 enum은 논리도에서 text로 축약했다. [일정 제약 검토 SQL](../planning/map-collab/planner-draft/model.sql)과 [검색·발행 계약](../domains/journey/features/realtime-planner/contracts/api-and-data-contracts.md)을 함께 검토한다. Azimutt용 SQL은 시각화용이며 운영 마이그레이션은 포함하지 않는다.
