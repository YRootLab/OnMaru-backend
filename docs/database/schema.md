> V084: 공개 관광 문자열의 영어 번역을 `public_content_translations(source_hash, locale)`에 저장합니다. 원문+프롬프트 버전 해시로 원천 변경 시 새 번역을 만들고 장소 원본·ID·좌표는 수정하지 않습니다. 사용자/후기 데이터는 이 캐시에 저장하지 않습니다.

> 현재 실행 스키마는 [Flyway 생성 문서](generated/schema.md)가 기준입니다. 이 문서는 이전 설계·이력 자료를 보존합니다.

// # Database Schema
//
// 이 문서는 온마루(OnMaru) 프로젝트의 데이터베이스 스키마 구조를 정의합니다.
// 최신 회원/세션/탐색/저장/VisitReview/ReviewLike 설계:
// 원천별 revision/FK, OAuth 확장, sync schedule/checkpoint 후속 스키마:
// ../spring/catalog-ingestion.md
// ../spring/identity-and-journey.md
// 게시 revision 및 lease: ../operations/runtime-and-reliability.md
// 새 DBML 기반 ERD entrypoint:
// ./schema.dbml
// Level 1 overview:
// ./overview.dbml
// V038은 operations_sync_runs에 nullable trigger_source, lifecycle_status,
// failure_phase, lease_generation을 추가해 Odii scheduler 실행 이력을 저장한다.
// V046은 별도 K-Contents 작품/별칭/촬영 관계/근거/태그/요약을 정규화한다.
// V049는 성공한 조사 job의 epoch별 서버 검증 결과, 검수 큐, 승인 감사를 별도 기록한다.
// V050은 TourAPI 선별 후보 전수의 내부 라벨 배치와 contentId별 판정·공식 자료
// 대조 결과와 출처 기반 장소 3줄 요약을 보존한다. batch는 결정 집합, 근거 감사
// 집합과 장소 요약 집합의 SHA-256을 가진다. V051은 공식 작품 조사 집합의
// SHA-256과 contentId 일치 제약을 추가한다. 이전 V050 배치는 그대로 유효하다.
// active pointer는 검증된 배치에만 전환한다. 이 테이블의 촬영 후보는 공개 관계가 아니며
// 공개 작품·장소 API는 계속 k_content_public_relations의 검증 근거 gate를 따른다.
// 제출 schema/prompt/model 버전을 job에 보존하고 입력 근거 bundle fingerprint로
// 재검증을 추적한다. 검수자는 관계 검수에서 특정 evidence ID를 확인한 뒤에만
// HUMAN_VERIFIED로 승격할 수 있다. 태그·요약 검수는 관계 상태를 바꾸지 않는다.
// worker가 제출한 URL·발췌는 출처 검증이 아니므로 기본 REVIEW_REQUIRED다.
// 서버가 원문·인용문을 독립 확인해 source_verified_at/by를 기록한 근거만
// 자동 confidence에 사용한다. 기존 검증 관계는 약한 재조사 결과로 강등하지 않는다.
// 신규 작품 API는 k_content_public_relations view를 사용하며 legacy 공개 경로와 분리된다.
// V047은 기존 kto-korean-tour active pointer와 분리된 주간 선별 탐색 run,
// 페이지 checkpoint, 후보/diff·격리, 수동 승인 감사, 공개 revision과 별도 active pointer를 둔다.
// 동일 TourAPI contentId는 catalog_place_sources의 기존 provider/dataset/language 키로
// catalog_place_identity UUID를 재사용한다. 후보는 공개가 아니며 상세·권리 검수와
// source fingerprint 및 목록/상세 hash 일치가 확인된 승인만 공개 revision에 들어간다.
// 신규 공개 조회는 selected_discovery_public_visible view를 사용한다. 승인 철회는
// 기존 active 행도 즉시 숨기며 pointer와 legacy 공개본은 변경하지 않는다.
// 누락·부분 실패는 active pointer를 자동 변경하지 않고, 운영자가 검토한
// 이전 PUBLISHED revision으로만 rollback할 수 있다.
// 관계 place_id는 catalog_place_identity 내부 UUID FK이며 외부 tourContentId는 FK가 아니다.
// 공개 조회는 k_content_public_relations view를 사용한다. 작품과 관계가 승인 상태이고
// VERIFIED 관계 근거가 최소 1개 있어야 노출된다. 근거 철회/상태 변경은 즉시 view에 반영된다.
// 상세 모델: ./modules/kcontents.dbml. 기존 screen-hanok API와 게시본은 변경하지 않는다.
// V045는 관리자 파이프라인 상세 조회를 위해 operations_sync_runs에 scope,
// requested_at, nullable progress snapshot을 추가한다. operations_sync_failures에는
// 실행별 sanitized 오류 코드·메시지·endpoint·content ID만 저장하며 credential,
// Authorization header, 개인정보와 전체 upstream payload는 저장하지 않는다.
// 최신 실행 조회와 실패 cursor page는 각각 dataset/latest, run/time/id index를 사용한다.
// V039는 관리자 cursor 목록의 필터 전체 건수와 keyset page 조회를 위해
// identity_members(status, created_at, id), 좌표 snapshot이 완전한
// community_visit_reviews(status, created_at, id), OPEN community_review_reports
// (reason, created_at, id)에 전용 index를 추가한다. totalCount count query에는
// cursor 조건을 적용하지 않아 첫 페이지와 다음 페이지가 같은 필터 전체 건수를 반환한다.
// 기존 status enum은 유지하며 STARTED→RUNNING, COMPLETED→SUCCEEDED,
// FAILED→FAILED, SKIPPED→ABANDONED로 대응한다. 다른 sync job은 새 컬럼을 null로 유지한다.
// 시작과 terminal은 같은 id로 독립 commit하며 terminal 재기록은 기존 terminal을 덮어쓰지 않는다.
// error_code에는 내부 오류 코드만 저장한다. counts의 fetched는 정상 수신 원천 story 수
// (중복·curation 제외 포함), mapped는 중복 제거·curation 후 성공적으로 변환한 story 수다.
// staged/published는 이전 revision 복사분을 포함한 spot+story 행 수이며 실패/skip의 published는 0이다.
// tombstones는 삭제 후보 spot+story 집계이며 실패의 counts는 관측된 부분값이다.
// 과거 run에는 fetched/mapped가 없을 수 있다. 운영 판정: ../operations/runbooks/odii-sync.md
// provider 원문·예외 메시지·credential은 저장하지 않고 DB 장애 시 로그가 진단 경로가 된다.
// 아래 DBML은 역사적 Odii 모델이며 새 migration의 전체 스키마가 아니다.
// Journey durable run의 최신 논리 계약은 ./modules/discovery.dbml의
// discovery_runs와 discovery_run_commands에 있다.
// 홈 여정 RAG의 목표 corpus/revision/문서/청크/384차원 임베딩/철회 논리 모델은
// ./modules/ai.dbml 및 AI 저장소의 RAG storage schema에 있다. 현재 운영 DDL이
// 아니라 FastAPI 소유 ai schema migration의 구현 기준이다.
// AI PostgreSQL 런타임(#785)은 pgvector extension이 포함된 환경에서 ai 전용 스키마(`ai`)와
// 최소 권한 그룹 역할(`onmaru_ai_runtime`, `onmaru_ai_migration`)을 운영한다.
// AI runtime 계정은 `ai` schema에서만 DML(SELECT/INSERT/UPDATE/DELETE) 권한을 가지며,
// `public`, `onmaru`, `onmaru_registry` 등 Spring 비즈니스 스키마에 대한 write 권한이 일체 금지된다.
// AI migration 계정은 `ai` schema 내 DDL/DML 권한을 가지며, Spring Flyway 기동 경로와 격리되어
// 독립 migration 아이덴티티 및 절차로만 DDL을 수행한다.
// command receipt와 run mutation은 같은 PostgreSQL transaction에서 commit되어야 하며,
// run snapshot이 SSE보다 우선하는 정답이다.
// Retention cleanup ledger와 late saved write 차단은 V015 Flyway migration을
// 기준으로 한다. operations_retention_deletion_ledger는 resource_type,
// resource_id, reason unique index로 replay-safe 삭제 기록을 남기고,
// identity_deletion_ledger가 REQUESTED/COMPLETED인 member의 saved resource와
// saved journey write는 trigger에서 거절한다.
// VisitReview의 최신 실행 스키마는 V007, V018, V021 Flyway migration을 기준으로 한다.
// community_visit_reviews의 mood(varchar, nullable), score(smallint, nullable),
// tags(jsonb array, 기본 [])는 지도 온기 후기 표시에 사용한다. mood는 북적/한적,
// score는 1..5로 DB와 애플리케이션 경계에서 검증한다.
// visitorCount는 V023 이후 활성 `kto-datalab-visitor` revision의 최신 COMPLETE
// 지역 관측값을 조회해 제공한다. 원천 결측은 0이 아니라 null이며 후기 자체에는
// 중복 저장하지 않는다.
// V024 이후 DataLab 지역 호출에 쓰는 catalog_region_source_codes row는
// catalog_region_source_code_verifications의 공식 HTTPS 근거, 검증 시각, 검증자를
// 반드시 가져야 한다. 미검증 code는 JDBC lookup에서 제외한다.
// V025는 공식 DataLab 지역별 방문자 수_GW의 전국 응답과 v4.1 활용 매뉴얼을 근거로
// 내부 법정동 코드와 다른 DataLab 코드(`SIDO:11`, `SIDO:52`, `SIGUNGU:11110`,
// `SIGUNGU:52110`)를 활성 Catalog 지역에 등록한다. Catalog 행이 Flyway 이후 적재되어도
// trigger가 mapping과 공식 검증 이력을 같은 DB에 기록한다.
// V027은 catalog_datalab_region_mappings를 source-code row의 DataLab 전용 기간 registry로
// 추가한다. 내부 지역과 DataLab code의 유효기간 중복, SIDO/SIGUNGU 계층·parent 불일치,
// 공식 verification row와 다른 ACTIVE provenance를 DB에서 거부한다. 종료된 mapping 뒤에는
// 새 valid_from 이력을 추가할 수 있다. PENDING/REJECTED mapping은 감사 이력에는 남지만 운영
// 수집 대상으로 선택되지 않는다.
// 스크린 한옥의 최신 게시 snapshot은 V019 Flyway migration을 기준으로 한다.
// catalog_screen_hanok_placements는 FastAPI 리서치 결과 중 출처 URL이 있는 항목만
// 저장하며, 전체 snapshot 교체 transaction으로 마지막 검증된 게시본을 보존한다.
// Catalog의 FE 공개 장소 ID는 V020 Flyway migration을 기준으로 한다.
// catalog_place_public_ids는 public_id(p-lowercase-kebab-case)와 catalog_place_identity UUID를
// 각각 PK/UNIQUE로 묶는다. 같은 pair의 재시도만 허용하며, Community는 이 mapping을 생성하거나
// 변경하지 않고 Catalog가 만든 mapping을 조회해서 VisitReview의 작성 시점 장소 snapshot에 사용한다.
// V021은 community_visit_reviews에 public_place_id, place_name, region_code, latitude, longitude를
// nullable migration으로 추가한다. 기존 row와의 호환을 위해 nullable로 도입하되 JDBC 신규 write는
// active·visit_review_eligible Catalog version을 조회한 뒤 모든 snapshot 필드를 채운다.
// V026은 V021 이전 VisitReview에 결정적 p-legacy-* 공개 ID를 등록하고 가능한 최신
// published Catalog version의 장소명·지역·좌표 snapshot을 backfill해 JDBC 전환 시
// 기존 후기가 조회에서 사라지지 않게 한다.
// V043의 catalog_external_places는 FE가 Kakao 검색에서 선택한 CLIENT_ASSERTED 장소를
// Catalog-owned identity/public ID에 연결한다. 이 row는 active dataset revision이나 지도
// 공개 projection에 자동 게시하지 않고 VisitReview 생성의 장소 snapshot source로만 쓴다.
// (provider, external_id)는 하나의 immutable place identity를 가리키며 public_place_id는
// Kakao ID를 노출하지 않는 p-ext-{32 lowercase hex} 형식이다. region 경계 미해결 장소는
// kr-unassigned로 보존하고 지역 집계에서 별도 관찰한다.
// 한옥 수결첩의 실행 스키마는 V028을 기준으로 한다. stamp_definitions와
// stamp_region_rules가 수결 표시 정보와 canonical 지역 조건을 소유하고,
// stamp_check_ins는 회원·Catalog 장소·15분 bucket 관계와 서버 판정 거리/정확도만 저장하며,
// CHECK(distance_meters - accuracy_meters <= 200)로 성공 판정 반경도 DB에서 보호한다.
// 요청 latitude/longitude 원문은 저장하지 않는다. stamp_awards는 회원별 수결을 한 번만
// 허용하며 trigger_check_in_id와 member_id의 복합 FK로 다른 회원의 체크인을 참조하지 못한다.
// 체크인·수결·idempotency receipt는 동일 JdbcTransactionRunner transaction으로 commit한다.
// V029의 stamp_ranking_profiles는 회원별 익명 랭킹 참여 설정을 저장한다. 참여 기본값은 false이며
// 미참여 시 ranking_public_id와 공개 닉네임 필드는 null이다. 참여 시에만 랜덤 공개 UUID,
// 생성형 닉네임과 정규화 닉네임, 동의 시각이 필수이고 withdrawn_at은 null이어야 한다.
// 참여 중인 공개 UUID와 정규화 닉네임에만 partial unique index가 적용된다. 회원 삭제는
// ON DELETE CASCADE로 설정 row를 함께 제거한다. 순위 점수는 stamp_awards에서 조회 시
// 계산하며 profile이나 별도 테이블에 저장하지 않는다.
// V030부터 production OAuth와 회원 lifecycle은 identity_members를 포함한 JDBC 원장을
// 단일 Source of Truth로 사용한다. identity_oauth_states.pkce_verifier_hash는 PKCE 검증값의
// SHA-256 hash만 저장하고 상태 consume 시 nonce/provider와 함께 원자적으로 검증한다.
// 탈퇴 cleanup은 DELETING 회원 row를 잠근 뒤 수결 획득·체크인·랭킹 profile과 회원 UUID를
// subject_id로 가진 HTTP idempotency receipt를 삭제한다. 각 receipt는 복합 키의 SHA-256으로
// 식별해 개인정보를 복제하지 않고 deletion ledger에 기록하며, 모든 대상이 사라진 뒤에만
// 회원 deletion ledger를 COMPLETED로 전환한다. DELETING tombstone은
// cleanup과 경합한 체크인 또는 랭킹 참여가 개인정보 row를 다시 만들지 못하게 한다.
// 탈퇴 후 동일 외부 계정으로 재로그인하면 DELETING 회원의 external account 연결을
// 원자적으로 해제하고 새 ACTIVE 회원·프로필에 연결한다. 이전 회원의 deletion ledger,
// 폐기된 세션과 데이터는 새 회원 ID로 이전하지 않으며 기존 cleanup 대상에 남는다.
// 기존 연결의 회원 ID에 유효한 관리자 제재가 있으면 연결을 해제하기 전에 로그인을 거부한다.
// V031은 TourAPI 국문 v4.4에서 기존 areaCode/sigunguCode를 대체한 법정동 코드
// lDongRegnCd/lDongSignguCd를 catalog_kto_korean_content_versions에 보존한다.
// 최초 areaBasedList2 전 페이지는 적격성 판정과 무관하게 원천 version에 저장하고,
// 공개 catalog_place_versions만 공식 lclsSystmCode2 분류명·좌표 정책을 통과한 행으로 구성한다.
// 제목에 "한옥"이 포함되는지는 공개 적격성 판정 기준으로 사용하지 않는다.
// V032는 한국관광공사 DataLab의 2026-08-23 전국 응답을 검증 snapshot으로 사용해
// 시도 16개와 시군구 269개의 provider code를 catalog_regions,
// catalog_region_source_codes, catalog_datalab_region_mappings에 등록한다.
// 매핑은 공식 data.go.kr URL과 검증 시각을 보존하며, API의 약 35일 제공 지연을 고려한
// 일별 방문자 동기화와 DB 기반 행정구역 원형 히트맵의 지역 레지스트리로 사용한다.
// V041은 정보지도 viewport의 TourAPI 법정동 시도/시군구 원본 코드를 한국어로 표시하기 위한
// map_region_display_names(provider_code PK, name, level) 조회표를 추가한다.
// 285개 이름은 V032에서 검증한 provider code snapshot을 사용하되 활성 dataset 생성 시점과
// 독립적으로 저장한다. viewport regionCode는 기존 필터 계약을 위해 그대로 유지하고,
// 사용자 표시용 name만 이 표에서 조회한다. 매핑되지 않은 값은 내부 코드 대신 '이 지역'으로 표시한다.
// V033은 ODII 공개 조회를 활성 revision 전체 Java snapshot 복원에서 PostgreSQL read model로
// 전환한다. audio_odii_spots.public_id와 audio_odii_stories.public_id는 기존 Java
// UUID.nameUUIDFromBytes 공개 ID와 동일한 generated stored UUID이며 (public_id, lang_code)
// unique index로 상세 탐색한다. 같은 provider ID의 언어별 identity는 허용하므로
// public_id 단독은 unique 제약으로 사용하지 않는다.
// 활성 목록은 audio_story_versions_active_page_idx로 keyset pagination하고, 인기 조회는
// audio_story_play_events_occurred_story_idx로 기간을 먼저 제한해 DB 안에서 집계한다.
// 자막은 기존 (revision_id, story_id, position) PK가 상세 한 건 조회와 순서를 모두 지원하므로
// 중복 index를 추가하지 않는다.
// Historical Odii model. The 2026-09-09 successor proposal is in
// ../planning/data-api-design.md; executable migrations are not yet created.
// V034는 Admin actor 계정/refresh session, 회원 제재, Catalog curation override와
// append-only Admin audit log의 저장 경계를 추가한다. Admin actor의 ADMIN/EDITOR role은
// 일반 회원의 USER 표시값과 분리한다. refresh token 원문은 저장하지 않고 SHA-256 hash만
// identity_admin_sessions에 저장하며, 후기/신고 변경은 기존 community moderation command와
// 같은 transaction에서 audit row를 남긴다. curation override는 TourAPI 원천 행을 수정하지 않고
// active Catalog projection에 별도로 적용한다.
// V044는 관리자 access token의 logout 직후 폐기와 계정 단위 전체 폐기 경계를 추가한다.
// identity_admin_access_token_revocations에는 token/JTI 원문이 아닌 SHA-256 JTI hash와 exp만
// 저장하며, identity_admin_accounts.tokens_valid_after 이전 iat의 token은 거부한다.
// production 인증은 두 값을 PostgreSQL에서 조회하고 장애 시 fail-closed 하며, 만료된 폐기 row는
// 시간당 bounded cleanup으로 제거한다.
// V037은 V036보다 먼저 게시된 활성 TourAPI revision의 지도 장소·카테고리·지역 집계
// projection 및 publication을 원천 장소 변경 없이 채운다. 지역 코드가 없는 장소도
// 위치와 공개 ID가 있으면 지도 목록에 포함하고 지역 집계에서는 제외한다.
// V072는 identity_member_profiles.onboarding_completed boolean NOT NULL DEFAULT false를 추가한다.
// 이관 전에 존재한 모든 프로필은 기존 이용 흐름을 보존하도록 true로 인정한다.
// 신규 회원은 false이며 성공한 프로필 PATCH와 같은 UPDATE에서 true로 전이하고 실패 시 유지한다.
// created_at/updated_at 및 자산 기본값으로 온보딩 이력을 추론하지 않는다. V042 자동 닉네임
// 복구도 updated_at을 변경하므로 시간 차이는 사용자의 명시적 설정 증거가 아니다.
// Flyway PostgreSQL transaction의 ALTER TABLE lock을 이관 UPDATE까지 유지해 동시 가입은
// migration commit 후 DEFAULT false로 저장된다. 이관 완료는 과거 설정 이력의 증명이 아니다.
// V040부터 identity_member_profiles가 OnMaru 회원의 현재 공개 프로필을 소유한다.
// display_name은 trim/NFC 처리된 2~20자 익명 이름이며 V042부터 유일하다.
// migration은 기존 중복 프로필의 첫 row를 유지하고 나머지를 결정적 익명 이름으로 복구한다. character_id는
// CHARACTER_01..10, background_id는 BACKGROUND_01..10의 고정 FE 자산 슬롯만 저장한다.
// 실제 캐릭터 이미지와 배경 HEX는 FE가 관리하며 DB에는 URL이나 HEX를 저장하지 않는다.
// migration은 기존 회원 UUID hash로 프로필을 결정적으로 backfill한다. 신규 회원은 OAuth
// 최초 연결 transaction에서 프로필을 함께 만들고, 후기 조회는 작성 당시 snapshot 대신
// 이 현재 profile을 batch join한다. 회원 row 삭제 시 profile은 ON DELETE CASCADE로 삭제된다.
// 파일 전체(Cmd+A)를 복사하여 https://dbdiagram.io/ 에 붙여넣으면 
// 에러 없이 시각화된 ERD(관계도)를 볼 수 있습니다.

// ---------------------------------------------------------

// 1. 관광지 (Tour Spot) 테이블
Table tour_spots {
  tid varchar [pk] // 관광지 ID
  tlid varchar [pk] // 관광지 언어 ID
  lang_code varchar // 언어 코드
  theme_category varchar // 테마 카테고리
  title varchar // 관광지명
  addr1 varchar // 주소 1 (시/도)
  addr2 varchar // 주소 2 (시/군/구)
  map_x varchar // 경도 (X 좌표)
  map_y varchar // 위도 (Y 좌표)
  lang_check varchar // 언어 제공 여부 체크
  image_url varchar // 대표 이미지 URL
  created_time varchar // 데이터 생성일시
  modified_time varchar // 데이터 수정일시
  sync_status varchar // 동기화 상태 (A, U, D)

  Note: '한국관광공사 오디(Odii) API의 관광지(Theme) 정보를 저장합니다.'
}

// 2. 오디오 가이드 (Audio Guide / Story) 테이블
Table audio_guides {
  stid varchar [pk] // 이야기 ID
  stlid varchar [pk] // 이야기 언어 ID
  tid varchar // 관광지 ID (FK)
  tlid varchar // 관광지 언어 ID (FK)
  lang_code varchar // 언어 코드
  title varchar // 콘텐츠 제목
  audio_title varchar // 오디오 제목
  script text // 오디오 도슨트 대본/자막
  play_time varchar // 재생 시간 (초)
  audio_url varchar // 오디오 URL
  image_url varchar // 대표 이미지 URL
  map_x varchar // 경도 (X 좌표)
  map_y varchar // 위도 (Y 좌표)
  created_time varchar // 데이터 생성일시
  modified_time varchar // 데이터 수정일시
  sync_status varchar // 동기화 상태 (A, U, D)

  Note: '특정 관광지에 속한 개별 이야기(도슨트) 정보를 저장합니다.'
}

// 2-1. Production revision/link 보강 (#197)
// 실제 PostgreSQL baseline은 docs/database/modules/audio.dbml 및
// V008-V010 Flyway migration을 기준으로 한다.
// - audio_revision_stages: staged revision의 ready/failure/row/tombstone 상태를 저장한다.
// - audio_spot_versions/audio_story_versions: source_modified_at, observed,
//   missing_observations를 보존해 LKG 복사와 tombstone publish를 지원한다.
// - audio_story_versions.transcript_provenance와 audio_subtitle_lines가
//   공개 projection의 transcriptStatus/transcript line을 구성한다.
// - audio_place_odii_links.review_status는 PENDING/APPROVED/REJECTED이며,
//   partial unique index audio_place_odii_links_one_approved_per_spot_uq로
//   spot별 APPROVED 연결을 최대 1개로 제한한다.

// 관계 (Relationships)
Ref: audio_guides.(tid, tlid) > tour_spots.(tid, tlid)
# K-Contents 조사 작업 경계 (V048, #686)

`k_content_research_jobs`는 장소별 조사 이유와 원천 fingerprint를 유일하게 보관한다. `QUEUED` 작업은 PostgreSQL `FOR UPDATE SKIP LOCKED`로 한 워커에게 15분 lease를 부여하며, 만료된 lease는 재시도 횟수 안에서 다시 가져갈 수 있다. 각 시도는 `k_content_research_runs`에 worker·시작/종료·결과로 기록한다.

`k_content_research_evidence`의 ID는 서버가 발급한다. 제출 시 `k_content_research_receipts`의 `(job_id, idempotency_key)`가 중복 확정을 막고, 같은 lease token·worker·payload의 재생만 같은 결과를 돌려준다. 제출 JSON의 모든 `evidenceId`/`evidenceIds`는 최상위 목록과 정확히 일치하고 모두 해당 job 소속이어야 한다. `SUCCEEDED`는 원시 조사 결과 접수 상태이며 공개 촬영 관계의 검증·게시는 별도 단계다. `k_content_research_events`는 lease·근거·제출·실패·운영 재큐잉 이력을 남긴다.

### AI source revision associations

`ai_source_revision_associations` retains `(public_id, place_id, revision_id)` independently of catalog revision cleanup. Publication records each public source membership transactionally. Withdrawals revoke every recorded historical source revision, including revisions whose catalog rows have expired. No foreign key to retained catalog revisions is used.

### AI 실행 사용량 예약 (#891)

`operations_admission_reservations`는 일일 카운트 차감과 같은 트랜잭션에 최초 `window_start`, 실행과 동일한 예약 `id`/`run_id`, 활성 슬롯 보유 여부를 저장한다. 종료 시 예약 행 잠금과 카운터 행 잠금 아래 `settled_at`/`refunded` 기록과 반환을 함께 확정하므로 반복 통지와 워커·취소·sweeper 경합에서도 한 번만 정산된다. `CLARIFICATION_REQUIRED`, `NO_RESULTS`, 실패 및 취소는 반환하고 결과가 있는 완료는 차감을 유지한다. 창이 이미 바뀌었다면 이전 창 사용량을 현재 창에서 빼지 않는다. 종료 정산 실패는 미정산 예약과 durable run을 조회하여 재시도한다.

V062는 기존 활성 실행을 `refund_eligible=false` 슬롯 전용 예약으로 보존한다. `expires_at`은 생성되지 않은 실행의 예약을 5분 후 회수하기 위한 시각이며, run INSERT guard와 회수 작업이 같은 예약 행을 잠가 늦은 실행 생성과 보상의 경합을 막는다. 전환·장애 영향은 [운영 절차](../operations/runbooks/journey-ai-usage-settlement.md)에 기록한다.

### 턴 진단과 반응 (#892, V063)

`journey_turn_diagnostics`는 내부 turn_id를 PK로 하고 run_id 인덱스로 조회한다. 안전 관문 전 질문은 NULL로 두며 PlanExecute의 SafeQueryFactory가 만든 safeQuery만 masked_query에 기록한다. 질문 원문, 오류 예외 본문, 반응 자유입력은 복사하지 않는다. member_id_hash는 회원 UUID와 일회성 무작위 salt를 SHA-256으로 해시하고 salt를 버려 턴 사이 연결을 막는다. 삭제는 이 해시를 역조회하지 않고 기존 exploration owner 관계를 이용한다. stage summary/latencies/versions는 제한된 projection만 저장하며 failure_code는 닫힌 코드다. 관리자 HTTP 조회·알림은 #893에서 다루며 현재는 내부 query port만 제공한다.

신규 turn 생성 때 행을 준비하고 완료·되묻기·실패·취소·만료의 run 전이가 같은 트랜잭션에서 종료 상태를 확정한다. 결과 persist의 단계 요약은 board/turn_response와 같은 트랜잭션으로 갱신한다. 최근 90일 중 run이 아직 남아 있는 기존 turn/run metadata는 migration에서 backfill하되 개인정보 관문을 복원할 수 없는 과거 질문은 NULL, 과거 단계 요약은 빈 값으로 남긴다. 원문을 추측해서 채우지 않는다.

`journey_turn_reactions`는 (turn_id,event_id)를 PK로 두고 event type/서버 시각만 저장한다. 두 테이블은 원본 turn 삭제에 cascade하고 대화 soft-delete 및 회원 DELETING 전이에 즉시 삭제한다. 탐색별 advisory transaction lock으로 진단 종료/반응 쓰기와 개인정보 삭제를 직렬화한다. 대화 삭제는 run→진단 lifecycle lock 순서를 유지한다. 90일보다 오래된 행은 매시간 최대 각 1,000개씩 SKIP LOCKED로 삭제하며 반복 실행해 잔여분을 정리한다.

운영 로그 `journey_turn_diagnostics`와 `journey.turn.diagnostics.recorded{status}`는 종료 상태 3종만 라벨로 사용하며 질문·회원·turn/run ID를 넣지 않는다. 관측 flag 후 프로세스 종료 시 지표가 누락될 수 있으므로 이 지표는 운영 추세용이고 진단 테이블이 정본이다. 안전 관문 이전 실패/legacy 경로는 masked_query와 AI 단계 지연이 없을 수 있으며 누락값을 원문이나 임의 수치로 보충하지 않는다.

BE의 plan/execute 경과 시간은 monotonic clock으로 기록하고 종료 전이는 마지막 BE stage/status 및 bounded DB wall-clock `backendTotal`을 보완한다. 과거 종료 턴의 경과 시간을 현재 시각으로 추정하지 않으며 backfill 지연은 비워 두고 신규 운영 지표에도 다시 집계하지 않는다. 신규 종료 지연은 0–300,000ms 범위로 한정하며 clock skew나 오래 지연된 종료에서는 이 한계가 적용된다.

기존 기술 run TTL(기본 1시간)이 진단의 90일 보존을 줄이지 않도록 diagnostics.run_id는 FK 없이 UUID를 유지한다. 원본 run 정리 후에도 run_id 조회가 가능하며 탈퇴·대화 삭제는 turn/owner 관계로 삭제한다. 이미 기술 정리된 과거 run 정보는 복원하지 않는다.

### #892 진단 장애와 개인정보 정책

진단은 사용자 추천의 가용성을 낮추지 않는 보조 기록이다. 개인정보 관문과 소유권/삭제 검증은 계속 fail-closed이며, 그 이후 진단 전용 safeQuery/plan summary 갱신만 한 번 시도하고 실패하면 내용·예외·식별자가 없는 고정 stage 로그를 남긴다. 동기 재시도나 원문 fallback은 없다. 결과와 진단은 정상 시 같은 트랜잭션에 저장하되 진단 갱신은 savepoint로 격리하므로 진단 SQL 실패만으로 이미 검증한 결과를 롤백하지 않는다. run/turn 진단 lifecycle 트리거도 진단 전용 하위 트랜잭션 실패를 격리하여 실행 종료와 사용량 정산을 보존한다. 반응 저장, 삭제 트리거, 권한 검증에는 이 정책을 적용하지 않는다. 연결 단절·savepoint 복구 불능 등 주 트랜잭션 자체의 장애는 정상 DB 실패로 처리한다. 진단 장애 동안 해당 metadata/종료 스냅샷은 누락될 수 있고 복구를 위해 사용자 원문을 재구성하지 않는다.

`member_id_hash`는 행 최초 생성 시 회원 UUID와 턴별 무작위 salt로 만들고 갱신 시 유지한다. 같은 회원의 서로 다른 턴은 연결할 수 없으며 **회원별 집계용 식별자가 아니다**. #892 AC의 턴/run 단위 진단과 실패 추적에 회원 간 연결이 필요하지 않아 이 개인정보 최소화 정책을 택했다. 안정 해시/HMAC 및 회원별 분석은 별도 요구·개인정보 검토 없이 도입하지 않는다. 삭제는 해시 역조회가 아니라 기존 owner/turn 관계로 처리한다.

### 탐색 운영 집계와 로컬 알림 (#893, V064)

`journey_diagnostic_aggregates`는 HOUR/DAY bucket별 count/latency snapshot만 보관한다. source는 #892 진단과 immutable turn 데이터이며 API는 삭제를 즉시 반영하는 live 조회를 쓴다. `journey_diagnostic_alerts`는 `(window_start,rule,policy_version)` 유일 이벤트, 최대5회 시도,30초 lease token, 다음 시도 시각과 상태를 보관한다. payload에는 집계 수치와 cohort 경계만 있고 질문/회원·turn/run ID/hash는 없다. `journey_diagnostic_local_receipts`는 alert_id PK/FK cascade인 로컬 receiver이며 외부 발송 테이블이 아니다. 원본 삭제/탈퇴 후 개별 데이터를 다시 조회하거나 export할 수 없고 outbox에도 재노출할 민감 데이터가 없다.

집계/outbox는 bucket/window 기준90일 뒤1000행/table 단위로 정리하고 receipt는 cascade 삭제한다. 외부 exactly-once는 보장하지 않으며 stable alert UUID를 receiver dedup 키로 전달해야 한다. 기본 임계/전송 disabled, 제품 D9/D10은 미확정 상태를 유지한다. 지표 분모·unknown coverage·역할/개인정보·실제 채널 승인 조건은 [관측 운영 runbook](../operations/runbooks/journey-diagnostic-operations.md)을 따른다.

V064의 `discovery_turns_created_id_idx(created_at DESC,id DESC)`는 전역 접수시간 cohort와 동률 keyset 조회를 지원한다. 대화별 첫턴 판정은 기존 exploration/created_at/id 인덱스를 사용한다.

### 턴 근거 등급 metadata (#895, JSONB additive shape)

새 물리 열/DDL 없이 기존 `discovery_explorations.board`와 `discovery_turns.turn_response`의 optional `grounding`에 같은 결과 transaction으로 저장한다. `places[placeId].claims`/summaryClaims의 tier와 reportedSources는 AI 보고 등급·출처의 구조 검사 결과이며 source 진위/의미의 독립 인증이 아니다. 기존 JSONB의 필드 부재/누락 tier는 NOT_REPORTED/nullable로 복원하며 C로 승격하지 않는다. 손상된 optional grounding은 기존 이유/summary/상태를 지우지 않고 metadata만 NOT_REPORTED로 처리한다. read hydration은 현재 공개 장소에 한해 새 metadata를 전달한다. 삭제/소유권은 기존 ExplorationService 경계를 그대로 따른다.

기존 reason/응답7필드와 저장 삭제 정책은 유지한다. NOT_REPORTED+[]는 조건 보고 부재이며 확인된 빈 목록/조건 충족이 아니다. 실제 조건보고·support_type/provenance 증명은 AI#165의 미완료 계약이다. JSONB shape 확장만이므로 migration version/registry 추가는 없고 현재 V064를 변경하지 않는다.
### #896 대화 맥락

`discovery_explorations.need_state`는 구조화된 니즈 슬롯의 JSON object, `shown_place_ids`는 이미 노출한 장소 ID의 JSON array다. `discovery_turns.need_state`에는 해당 턴의 슬롯 snapshot을 저장하며, SafeQueryRequest에는 원문 대화 대신 최대 5개 typed turn summary, 최대 10개 lastResults, shownPlaceIds와 loop만 optional `conversationContext`로 전달한다.


### V073 시드 후기 지역 복구 (#865, #877)

`community_visit_reviews.region_code`는 `catalog_regions.code`를 사용한다. V073은 `54500700-` 시드 ID에 한해 유일한 활성 KTO_DATALAB SIGUNGU 매핑이 있는 숫자 코드를 내부 코드로 복구한다. 일반 회원 후기와 매핑 불명 데이터는 보존한다. 새 시드 생성은 임의 종로구 기본값 없이 지역 매핑을 사용한다.

## V074 migration metadata 정리 (#803)

`onmaru_registry.migration_version_reservations`를 제거한다. Flyway history가 실행 이력의 단일 기준이며 업무 테이블 변경은 없다. 과거 SQL의 reservation INSERT는 checksum 보존을 위해 유지한다.
// #1003 v0.7 · trip_stops 공개 방문에 발행 버전·제공처·분류·기준일을 묶어 저장한다. 직접 입력은 모두 NULL. 검토안은 docs/planning/map-collab/planner-draft/model.sql 참조.
// #1003 공동 플래너·지역 검색 제안은 ./modules/planner.dbml 및 ./schema.dbml 참조.

### #1008 여행 플래너 Spring 실행 기준

V075__1008_trip_planner.sql을 V074 이후 적용한다. 기존 방은 MAP이며 플랜 생성 트랜잭션이 PLANNER로 전환하고 만료일을 비운다. trip_stops.place_public_id는 planner_catalog.public_id를 참조한다. 장소의 이름과 분류, 좌표, 출처 기준일 및 리비전은 방문 시점에 복사한다. 검색에서 제외된 장소도 기존 방문을 유지하도록 active만 끈다. planner_grid는 H3 해상도 3·4의 범주별 집계이며 원본과 같은 트랜잭션에서 교체한다. planner_region_coverage와 planner_place_search는 별도 카탈로그 연결용이며 현재 검색은 planner_catalog를 읽는다. 개인 보관본의 버전과 일기 작업은 소유자로 격리한다. 월별 reserved와 used의 합은 최대 3이다.

### V076 · 여행 플래너 개인 대화

planner_turns는 회원과 플랜에 종속되며 둘 중 하나를 물리 삭제하면 함께 삭제한다. day_id는 날짜를 삭제해도 남는 대화 시점의 값이다. 일정에 추가할 때 날짜와 카탈로그 버전을 다시 검사한다. 동일 회원·플랜·op_id는 한 번만 처리한다. 동일 회원·플랜·thread_id의 RUNNING은 부분 고유 인덱스로 한 건만 허용한다. 모델 호출은 두 트랜잭션 사이에서 수행한다. 다음 요청에서 1분이 지난 미완료 행은 FAILED로 회수한다. 질문과 응답은 방 이벤트와 공유 내보내기에서 제외한다.

### V077 · 일기 삽화

diary_art는 diary_jobs의 1~4번 장에 대응한다. 원본 삭제 시 함께 삭제한다. 작업 행을 잠그고 완료 가능 여부를 확인한 뒤 생성 파일과 일기 결과, 예약 횟수를 한 트랜잭션에서 확정한다. 기본 그림은 바이트를 저장하지 않는다. 작업당 최대 12 MiB가 추가되므로 저장소와 백업 용량을 추적한다. 그림 조회는 소유자와 성공 여부를 조인으로 확인한다.

### V078 · 전국 장소 검색 후보 인덱스

onmaru.planner_bigrams(text)는 기존 정규화된 검색 문자열에서 인접한 두 글자 배열을 만든다. planner_catalog_bigrams는 active 행만 대상으로 하는 표현식 GIN 인덱스다. 전국·지역 검색에서 두 글자 이상 입력하면 배열 포함으로 후보를 줄이고 strpos로 정확한 연속 문자열을 다시 검사한다. 한 글자와 NEARBY는 기존 조건을 유지한다. 별도 확장 설치나 API 필드 변경은 없다.

기존 대량 데이터가 있는 DB에서는 일반 CREATE INDEX가 적재 쓰기를 막을 수 있다. 스테이징에서 생성 시간과 WAL·디스크 여유를 확인하고 발행 작업과 겹치지 않게 적용한다. 앱을 이전 버전으로 되돌릴 때는 인덱스와 함수를 그대로 둬도 된다. 이번 변경 이후 쿼리를 사용하는 앱이 남아 있는 동안 함수를 제거하면 안 된다.

### V079 · 전국 고빈도 검색의 정렬 인덱스

planner_catalog_rank_prefix는 활성 장소를 한옥 우선, 이름, 공개 ID 순으로 읽는 부분 B-tree 인덱스다. 전국 두 글자 자유 검색만 앞 2,048개를 먼저 확인한다. 분류와 연속 문자열 필터를 적용하고 해당 페이지의 10개 및 다음 1개가 확보된 경우에만 바로 반환한다. 부족하면 기존 전체 검색을 실행한다. 두 결과를 합치지 않는다. 새 테이블이나 별도 캐시가 없어 발행 트랜잭션에서 활성 상태가 바뀌면 함께 반영된다.

추가 인덱스 크기는 로컬 893,199행 적재 직후 약 84MiB다. 대량 적재 전 생성하는 경우와 기존 DB 위에서 실행하는 경우의 락·생성 비용이 다르다. 운영 적용 시 적재와 분리하고 쓰기 차단 시간 및 WAL 증가량을 사전 확인한다. API 응답이나 DBML의 관계 변경은 없다.

## V080 수결첩과 플래너 연결 (#1009)

V079 검색 인덱스 이후 stamp_activity_days, stamp_reward_definitions, stamp_reward_claims, stamp_reward_equipment, stamp_listening을 생성한다. 플랜 첫 저장과 일기 성공을 포함한 활동일은 한국 날짜로 하루 한 건이다. 상세 제약은 generated/schema.md 참조.

통합 V080 구조는 [DBML](planner-stamp.dbml)과 [전체](azimutt/exports/onmaru-integrated-v080.pdf), [플래너](azimutt/exports/onmaru-planner-v080.pdf), [수결첩](azimutt/exports/onmaru-stamp-v080.pdf) 도면에서 확인한다. 재생성은 python3 scripts/database/plan_stamp_erd.py로 수행한다.

## 로그인 앱 방문 활동일 (#1095)

V083은 stamp_activity_days.source에 APP_VISIT를 추가한다. 로그인한 회원의 방문 API가 서버 시각을 Asia/Seoul 날짜로 변환하여 기존 stamp_credit_day 함수를 호출한다. 기존 회원·날짜 기본키와 회원별 트랜잭션 잠금으로 반복·동시 방문 및 체크인·기존 활동과의 중복을 방지한다. 과거 활동일과 인장·보상은 유지하며, 방문만으로 지역 인장을 지급하지 않는다. 하루를 쉬어도 누적 일수는 초기화하지 않는다.

V085에서 public_content_translations의 locale 허용값을 en, ja, zh로 확장한다. 한국어는 원본을 사용한다.
