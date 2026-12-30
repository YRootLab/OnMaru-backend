# Google·네이버·Apple 로그인과 탈퇴

## 활성화 순서

1. PostgreSQL에 V082를 적용한다. 세 제공자는 JDBC 회원 저장소를 사용하는 Spring production 프로필에서 활성화한다. 스테이징도 이 프로필을 사용한다. 개발용 인메모리 환경에서는 기본값인 비활성을 유지한다.
2. 각 제공자의 웹 클라이언트에 다음 콜백 URL을 등록한다. 환경별로 클라이언트와 비밀값을 분리한다.

| 제공자 | 스테이징 | 운영 |
|---|---|---|
| Google | https://staging-api.onmaru.site/auth/google/callback | https://api.onmaru.site/auth/google/callback |
| 네이버 | https://staging-api.onmaru.site/auth/naver/callback | https://api.onmaru.site/auth/naver/callback |
| Apple | https://staging-api.onmaru.site/auth/apple/callback | https://api.onmaru.site/auth/apple/callback |

3. 서버의 비공개 설정에 아래 값을 넣고 재시작한다. Lightsail 환경 예시 파일을 참고한다. 비밀값과 제공자 토큰은 FE 변수, 저장소, 로그에 남기지 않는다.

| 환경 변수 | 값 |
|---|---|
| ONMARU_OAUTH_GRANTKEY | 갱신 토큰 암호화 전용 무작위 32바이트의 표준 Base64. 같은 환경의 모든 인스턴스가 공유한다. 기존 암호문을 이관하기 전 키를 교체하지 않는다. |
| ONMARU_OAUTH_KAKAO_FRONTENDBASEURL | 모든 제공자가 공유하는 FE 복귀 origin |
| ONMARU_OAUTH_{GOOGLE,NAVER,APPLE}_ENABLED | 해당 제공자만 true |
| ONMARU_OAUTH_{GOOGLE,NAVER,APPLE}_CLIENTID | 웹 클라이언트 ID. Apple은 Sign in with Apple이 연결된 Services ID |
| ONMARU_OAUTH_{GOOGLE,NAVER,APPLE}_REDIRECTURI | 위 표의 해당 URL |
| ONMARU_OAUTH_{GOOGLE,NAVER}_CLIENTSECRET | 제공자별 클라이언트 시크릿 |
| ONMARU_OAUTH_APPLE_TEAMID, ONMARU_OAUTH_APPLE_KEYID | Apple 개발자 팀 및 키 식별자 |
| ONMARU_OAUTH_APPLE_PRIVATEKEY | Apple .p8 개인키에서 PEM 헤더·푸터와 줄바꿈을 제거한 PKCS#8 DER의 표준 Base64 |

4. API 준비 후 해당 FE 빌드 변수만 true로 설정한다. NEXT_PUBLIC_GOOGLE_LOGIN_ENABLED, NEXT_PUBLIC_NAVER_LOGIN_ENABLED, NEXT_PUBLIC_APPLE_LOGIN_ENABLED는 기본값이 모두 false다. 로그인 노출을 중단할 때는 FE부터 끈다. 서버 제공자를 끄면 해당 토큰 폐기 작업도 중단되므로 남은 요청을 확인한다.

## 인증과 세션

브라우저가 GET /auth/{google|naver|apple}/login으로 이동한다. returnTo는 내부 경로이며 선택 인자 explorationId는 UUID다. 서버가 제공자와 브라우저 쿠키에 묶인 일회용 state를 먼저 소비한다. Google은 PKCE와 오프라인 동의를 사용하며 갱신 토큰을 받기 위해 재로그인에도 동의 화면을 요청한다. 네이버는 토큰 교환 시 state를 전송한다. Apple은 이메일과 이름 권한 없이 code와 query 방식으로 응답받고, 서명·발급자·대상·시간·nonce를 검증한다. 클라이언트 인증 JWT는 요청마다 5분 유효기간으로 서명한다.

회원 키는 제공자·발급자·고유 식별자 조합이다. 이메일로 회원을 병합하지 않는다. 성공하면 HttpOnly 세션 쿠키를 발급하고 원래 경로에 auth=success를 붙인다. 취소나 실패는 /discover?auth=failed로 복귀한다. 외부 호출의 연결 제한은 3초, 읽기 제한은 5초다. 인가 코드 교환은 자동 재시도하지 않는다.

- POST /api/v1/auth/logout은 현재 온마루 세션과 쿠키만 만료한다. 제공자 사이트의 로그인은 유지된다.
- DELETE /api/v1/members/me는 DELETING 상태, 삭제 원장 기록, 전체 세션 무효화를 한 트랜잭션에서 처리한다. 202는 삭제 접수다. 최종 데이터 삭제 완료를 의미하지 않는다.
- 새 세 제공자의 갱신 토큰은 AES-GCM으로 암호화한다. 삭제 원장이 생기면 15초 주기로 제공자마다 한 건씩 폐기하며 실패 시 최대 60분 간격으로 재시도한다. 정상 폐기된 암호문은 삭제한다. 이전 계정에 남은 토큰이 있는 동안 같은 제공자 계정의 재가입을 보류한다. 카카오는 기존 처리 범위를 유지한다.
- 장애 확인 시 identity_oauth_grants와 identity_deletion_ledger를 member_id로 조인해 provider별 건수와 attempts, retry_at을 확인한다. 서버 로그의 OAuth revocation pending 경고를 확인하고 키와 제공자 설정을 복구한다.

## 스테이징 확인

제공자별로 최초 로그인, 재로그인 회원 ID 일치, 취소, 복귀 쿼리 보존을 확인한다. 두 브라우저에서 같은 계정으로 로그인한 뒤 한쪽 로그아웃 시 반대쪽에서 회원 조회가 되는지 확인한다. 탈퇴 접수 후에는 양쪽 모두 인증이 만료되고 토큰 폐기가 완료된 후 재가입 시 새 회원 ID가 발급되어야 한다.

[Google OAuth](https://developers.google.com/identity/protocols/oauth2/web-server) · [네이버 로그인](https://developers.naver.com/docs/login/api/api.md) · [Apple 웹 인증](https://developer.apple.com/documentation/signinwithapple/incorporating-sign-in-with-apple-into-other-platforms) · [Apple 계정 삭제](https://developer.apple.com/documentation/technotes/tn3194-handling-account-deletions-and-revoking-tokens-for-sign-in-with-apple)
