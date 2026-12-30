-- #1095 로그인 앱 방문도 기존 회원·한국 날짜별 유일성으로 하루 한 번 적립한다.
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';
ALTER TABLE onmaru.stamp_activity_days
    DROP CONSTRAINT stamp_activity_days_source_check;
ALTER TABLE onmaru.stamp_activity_days
    ADD CONSTRAINT stamp_activity_days_source_check CHECK
    (source IN ('CHECK_IN','AUDIO_COMPLETE','PLAN_CREATE','REVIEW_CREATE','DIARY_CREATE','APP_VISIT'));
