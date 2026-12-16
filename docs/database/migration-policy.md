# Flyway migration 정책

실행 스키마의 기준은 Flyway SQL과 `flyway_schema_history`다. #803의 V074부터 별도 reservation INSERT와 JSON registry를 작성하지 않는다. V001~V073의 SQL은 기존 설치의 checksum 호환을 위해 원문을 유지하며 clean install 때 과거 reservation 테이블을 만들었다가 V074에서 제거한다.

## 새 migration 작성

`V074__803_remove_migration_reservations.sql`처럼 3자리 이상의 증가하는 숫자와 소문자 snake_case 설명을 사용한다. SQL 첫 주석과 PR에 Issue를 연결한다. 최신 origin/develop을 fetch한 후 번호 중복을 확인한다. 동시에 예약한 번호가 충돌하면 아직 배포하지 않은 신규 migration의 번호를 바꾸고 다시 검증한다.

기존 migration의 수정·삭제·rename은 금지한다. `node scripts/verify-migration-policy.mjs origin/develop`은 기존 파일 변경과 새 번호 중복을 DB 없이 검사한다. CI에서는 PR base 전체 이력을 checkout하여 정확한 base SHA와 비교한다.

## 변경과 복구

expand → backfill → contract를 별도 단계로 나눈다. 읽기·쓰기 호환 기간을 확보하고 backfill은 제한된 배치와 재시도 가능한 키로 실행한다. DDL은 lock_timeout과 실행 예산을 명시하며 장기 잠금이 발생하면 실패 후 원인을 조사한다. 운영 데이터나 인증정보를 로컬 검증에 사용하지 않는다.

이미 적용된 SQL을 되돌리거나 history를 편집하지 않는다. 실패 시 트랜잭션 rollback 여부를 확인하고 새 forward migration으로 복구한다. 파괴적 contract는 백업·복구 검증과 이전 애플리케이션 호환성 판단을 거친다. V074는 업무 데이터를 삭제하지 않으며 중복 reservation metadata만 제거한다.

## 사용처 감사

실행 코드는 reservation 테이블을 조회하지 않는다. 기존 참조는 migration SQL, JSON 중복 검사, baseline·지도 migration 테스트와 과거 작업 문서에 있었다. JSON과 의무 검사 및 최신 상태에서 reservation을 기대하던 테스트를 제거한다. 과거 작업 기록은 당시 증거로 보존한다. DBML/Azimutt는 #806에서 전환하며 현재 실행 스키마의 증거로 사용하지 않는다.
