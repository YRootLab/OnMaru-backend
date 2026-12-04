# #895 근거 등급 추적성

기존 frozen FE/BE planning matrix는 변경하지 않는다. BE#895는 AI#128/PR143 및 pinned047d83be의 EvidenceSet/ValidatedProposal과 연결된다.

| 요구 | 저장/공개 경계 | 검증/미완료 |
|---|---|---|
| 등급 수용/참조 검증 | Mapper + wire tier enum, 기존 공개/필터/hash/version | A/B/C 상한·누락/혼합·다른장소/없는ref·summary게시장소·legacy 회귀 |
| 원자 저장/재조회 | 기존 board/turn_response JSONB grounding | 같은tx/rollback/legacy/손상metadata/삭제·소유권, DDL없음 |
| FE 장소 이유/출처 | optional grounding.places + summaryClaims + reportedSources | 기존reason/응답7필드 유지, 현재 비공개 장소 metadata 제외 |
| 확인 불가 조건 | NOT_REPORTED+[] | 실제보고/조건충족 아님, REPORTED 미발행, AI#165/BE895 AC3 미완료 |
| 기존 schema drift | optional placeReasons + 명시PROPOSAL variant | #886 관련; 카드3/5 상한은 #906에서 별도 결정, 현재상한 불변 |
