# #895 근거 등급 수용과 전달 계획

- feature/895-evidence-tiers, develop2ffd1230 기반. Issue895 OPEN/담당자·댓글·중복PR 없음 확인.
- AI128/PR143(b380fea) 및 최신develop047d83be의 EvidenceSet/ValidatedProposal·generation validator/책임 문서와 BE ADR0007을 대조했다.
- tier는 A(카탈로그 위치·분류)/B(원문 특징·분위기, 출처 표시)/C(편집 검수)의 AI 보고값이다. BE는 source 의미/진위 독립검증을 주장하지 않고 참조·장소·상한과 기존 공개자격/버전/hash/filter 권한을 검사한다. A의 FACT+CANONICAL_VALUE 중 wire에서 확인되는 FACT만 검사하고 support_type 간극은 별도 계약 이슈로 분리한다. 문자열 의미 휴리스틱 없음.

## AC와 API

- [ ] AC1: optional tier A/B/C 수용, reference별 ceiling(A<B<C), 혼합근거/누락/위조/교차장소·summary 권한 회귀. 같은 JSONB result transaction의 board/turn_response에 grounding을 저장하고 재조회/FE로 전달.
- [ ] AC2: 기존 생성자·reason 문자열·응답7필드 보존, absent tier는 null이며 C/UNKNOWN으로 대체하지 않음. legacy JSONB 및 hydration/delete 회귀.
- [ ] AC3 일부만 준비: grounding의 unverifiedConditionsStatus=NOT_REPORTED와 []는 보고없음이다. 실제 확인된 빈목록/조건충족 아님. 현재 wire에 실제 목록이 없어 REPORTED는 발행하지 않으며 실제 조건 보고는 미완료로 남김.

optional grounding: places[placeId].claims + summaryClaims, claim의 tier(nullable), reportedSources(근거ID/소유placeId/출처ID·revision/tier nullable), verificationScope=STRUCTURAL_ONLY, NOT_REPORTED/[]다. 미공개로 바뀐 장소의 새 metadata는 hydrate 시 제외한다. 임의 source URL/조건/semantic support는 만들지 않는다.

기존 JSONB의 optional shape 확장이므로 DDL/새 registry 예약은 불필요하고 schema문서를 동시 갱신한다. upstream planning snapshot은 보존한다. 공유 경계는 Mapper/Codec 증거부분, worker/result command/store, TurnResponse/board와 hydrateTurnBoard, journey OpenAPI·계약·로그다. #894 질문/되묻기와 #898 planv2, AIevalCLI는 수정하지 않는다.

검증: Mapper/codec 단위·계약, JDBC 같은tx/legacy/삭제/turn 재조회, live FE hydration, 전체unit-contract/JAR/Node/필수CI. PR은 Refs#895로 실제조건 AC를 숨기지 않으며 외부리뷰/merge전보고. 실제알림/운영배포 없음.
