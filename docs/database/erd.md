# 실행 스키마 ERD

Flyway를 일회용 PostgreSQL 17/PostGIS에 적용한 실제 catalog가 기준이다. [전체 ERD](generated/service-erd.svg), [전체 테이블·제약·인덱스](generated/schema.md), [canonical snapshot](generated/snapshot.json)을 함께 읽는다. SVG는 테이블별 처음 9개 컬럼과 실제 FK 연결을 보여주며 전체 컬럼·PK/UK/check/index 정의는 생성 Markdown에서 확인한다.

## 도메인별 보기

- [여행 플래너 · 공동 편집과 개인 일기](generated/planner-erd.svg)

- [Identity](generated/identity-erd.svg)
- [Catalog](generated/catalog-erd.svg)
- [Journey](generated/journey-erd.svg)
- [Community](generated/community-erd.svg)
- [Operations](generated/operations-erd.svg)

## 수동 관계 설명

SQL FK가 없는 application-level 참조와 polymorphic resource ID는 자동 FK 선으로 추정하지 않는다. 기존 `modules/*.dbml`과 `schema.dbml`은 역사적 논리 설계로 보존하며 실행 DB의 제약을 보장하지 않는다. 기존 논리 관계 전체는 아래 보존 원문에서 확인할 수 있다. 신규·변경 관계는 실제 migration을 우선하고, SQL 제약이 없는 이유와 검증 책임을 이 문서에 기록한다.

- [이전 통합 논리 설계](schema.dbml)
- [이전 도메인 설계](modules/)
- [이전 Azimutt 산출물](azimutt/README.md)

관계별 parity 결과는 `generated/legacy-parity.json`에 기록한다. DBML의 논리 테이블 이름이 실제 테이블과 일치하지 않는 항목은 자동으로 같다고 주장하지 않고 수동 검토 대상으로 남긴다. 보존 원문은 삭제하지 않는다.

## 이전 설계와 실행 DB의 차이

초기 parity 검사에서 DBML 테이블 선언 125건 중 114건이 이름 기준으로 존재한다(중복 선언 포함). 불일치 선언은 AI 문서·chunk·embedding·corpus·revocation·sync 논리 테이블들과 `operations_idempotency`다. AI 논리 설계는 AI-engine 저장 계약을 위한 보존 자료이며 이 BE의 Flyway 테이블로 추가하지 않는다. `operations_idempotency`는 이전 범용 설계이고 현재 실행 스키마는 journey queue/credit 등의 각 업무 저장소에 idempotency key와 unique 제약을 둔다. 이름 일치는 컬럼·제약 동일성의 보장이 아니므로 실제 컬럼·제약은 snapshot과 generated/schema.md를 기준으로 확인한다. 원문 144개 관계 선언은 legacy-parity.json에 그대로 보존한다.

`legacy-parity.json`에는 각 논리 테이블의 DBML 컬럼·표기 타입과 실제 PostgreSQL 컬럼·타입, 양쪽에만 존재하는 컬럼 목록도 함께 기록한다. DBML의 `varchar`와 PostgreSQL의 `varchar` 같은 표기 대응은 원문을 유지하며 타입·인덱스·nullable 제약을 자동으로 동일하다고 간주하지 않는다. 현재 제약의 정확한 정의는 snapshot의 constraints/indexes로 검토한다.
