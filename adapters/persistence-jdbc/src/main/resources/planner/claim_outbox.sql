-- 트랜잭션에서 선두 한 건을 임대한다. 커밋 후에만 발행한다.
WITH head AS (
    SELECT e.plan_id, e.revision
    FROM onmaru.trip_events e
    WHERE e.published_at IS NULL AND e.next_attempt_at <= now()
      AND NOT EXISTS (
          SELECT 1 FROM onmaru.trip_events prior
          WHERE prior.plan_id=e.plan_id AND prior.published_at IS NULL
            AND prior.revision < e.revision
      )
    ORDER BY e.next_attempt_at, e.plan_id, e.revision
    LIMIT 1 FOR UPDATE OF e SKIP LOCKED
)
UPDATE onmaru.trip_events e
SET attempts=e.attempts+1, next_attempt_at=now()+interval '30 seconds'
FROM head h WHERE (e.plan_id,e.revision)=(h.plan_id,h.revision)
RETURNING e.plan_id,e.revision,e.attempts,e.op_id,e.actor_id,e.kind,
          e.changed_day_ids,e.meta_changed,e.created_at
