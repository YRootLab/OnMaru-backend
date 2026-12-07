# 활성 여정 SSE 재구독 (#842)

탐색 snapshot의 `latestRun.eventsUrl`과 단독 run snapshot의 `eventsUrl`은 QUEUED/RUNNING에서 동일한 현재 origin 상대 경로를 제공한다. 새로고침·기존 대화 선택·탭 복귀·SSE reset 시 snapshot을 다시 조회하고 반환된 URL로 구독한다. FE는 경로를 재조립하지 않는다.

COMPLETED/FAILED/CANCELLED는 null이며 재구독하지 않는다. URL에는 인증·CSRF·비밀 토큰을 포함하지 않는다. 인증 쿠키 및 기존 SSE 인증 정책을 사용한다.
