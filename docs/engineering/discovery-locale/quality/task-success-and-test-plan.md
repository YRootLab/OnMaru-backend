# 수용 기준

| 식별자 | 확인한 항목 | 보류한 항목 |
|---|---|---|
| REQ-01 · AC-01 | 현재와 보존 시점, 승인 철회, 드라마·영화와 태그 조건, 첫 두 페이지 일치, 별도 상세 호출 횟수 | 운영 실행 계획, 실제 언어별 정렬 키 호환, 후보가 없는 부하의 회귀 해소 |
| REQ-02 · AC-02 | 언어별 응답 분리, 번역 대역 15쌍, 첫 반환 후 재조회 | 실제 AI 지연과 번역 정확도, 첫 페이지 번역 완성률 |
| REQ-03 · AC-03 | 네 언어 메시지 키, 단위와 변수, FE 회귀 테스트 | 운영 로그인 상태, 초기 프레임과 모든 모달, 모바일·데스크톱 전환 |

비교 실행과 별도로 Gradle의 JdbcDiscoveryReadStoreTests, DiscoveryControllerTests, PublicContentLocalizationAdviceTests 및 자동 포함 아키텍처 테스트 13건을 통과했다. FE는 tsc --noEmit과 vitest run src/i18n/visit.test.ts src/features/{stamp,hanok-archive,seasons,k-culture-discovery} --testTimeout=20000으로 63개 파일의 205개 테스트와 타입 검사를 통과했다. 전체 CI를 대체하지 않는다.
