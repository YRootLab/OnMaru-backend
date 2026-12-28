-- 동일한 임대 차수만 발행 완료를 기록할 수 있다.
UPDATE onmaru.trip_events SET published_at=now()
WHERE plan_id=? AND revision=? AND attempts=? AND published_at IS NULL
RETURNING revision
