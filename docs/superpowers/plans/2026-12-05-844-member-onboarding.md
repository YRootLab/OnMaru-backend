# #844 회원 온보딩 상태 서버 저장 계획

사용자가 승인한 서버 기반 완료 여부 설계를 BE/FE에 구현한다. 배포는 이번 구현 검증 후 별도 단계로 남긴다.

1. BE: MemberProfile/MemberSummary/GET·PATCH me 응답에 onboardingCompleted boolean. 신규 false, 성공한 프로필 PATCH는 true, 실패는 유지. JDBC와 in-memory 동작 동일. 프로필 저장과 상태 전이를 같은 DB UPDATE에서 처리.
2. DB: 최신 registry 다음 migration 추가 및 schema 문서 동기화. 기존 이관 정책 사용자 승인: 기존 회원 전체 완료 grandfather, migration 이후 신규 회원만 미완료. updated_at은 V042 자동 닉네임 복구로도 바뀌므로 근거로 쓰지 않음. 기본 캐릭터·배경만으로 추정하지 않음.
3. FE: API optional boolean을 배포 호환성에 맞춰 파싱. true/false가 제공되면 서버를 우선한다. 구 BE에서 필드 누락일 때만 기존 localStorage fallback을 한시 유지하여 선행 FE 배포시 재온보딩 방지. 저장 성공 응답으로 상태 갱신, false를 localStorage로 덮지 않음.
4. 회귀: 신규/성공/실패/재수정, DB 재조회·세션 새로고침, FE 다른 브라우저와 명시적 false/true/누락 테스트. 계약/스키마/registry 검증과 FE 빌드.
5. 독립 리뷰 후 결과와 한계를 보고. Issue는 병합·운영 완료 전 닫지 않음.
