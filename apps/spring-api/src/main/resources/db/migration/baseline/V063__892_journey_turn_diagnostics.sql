-- onmaru-checksum: journey-turn-diagnostics-v063-20261130
CREATE TABLE onmaru.journey_turn_diagnostics (
    turn_id uuid PRIMARY KEY REFERENCES onmaru.discovery_turns(id) ON DELETE CASCADE,
    run_id uuid NOT NULL, -- retained after the shorter technical discovery_runs TTL
    member_id_hash varchar(64),
    masked_query varchar(240),
    step_summary jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(step_summary) = 'object'),
    failure_code varchar(64),
    stage_latencies_ms jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(stage_latencies_ms) = 'object'),
    versions jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(versions) = 'object'),
    status varchar NOT NULL,
    outcome varchar,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    finalized_at timestamptz,
    observed_at timestamptz,
    CHECK (member_id_hash IS NULL OR member_id_hash ~ '^[a-f0-9]{64}$'),
    CHECK (failure_code IS NULL OR failure_code ~ '^[A-Z][A-Z0-9_]{0,63}$')
);
CREATE INDEX journey_turn_diagnostics_run_idx ON onmaru.journey_turn_diagnostics(run_id);
CREATE INDEX journey_turn_diagnostics_retention_idx ON onmaru.journey_turn_diagnostics(created_at);
CREATE INDEX journey_turn_diagnostics_observation_idx ON onmaru.journey_turn_diagnostics(finalized_at) WHERE observed_at IS NULL;
CREATE TABLE onmaru.journey_turn_reactions (
    turn_id uuid NOT NULL REFERENCES onmaru.discovery_turns(id) ON DELETE CASCADE,
    event_id uuid NOT NULL,
    event_type varchar NOT NULL CHECK (event_type IN (
        'CLARIFICATION_CHOICE','CLARIFICATION_FREE_INPUT','CLARIFICATION_SKIP','CHIP_EDIT',
        'CARD_CLICK','LIKE','DISLIKE','NO_RESPONSE_EXIT')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY(turn_id, event_id)
);
CREATE INDEX journey_turn_reactions_retention_idx ON onmaru.journey_turn_reactions(created_at);

CREATE FUNCTION onmaru.record_journey_turn_diagnostic(p_run uuid, p_backfill boolean DEFAULT false) RETURNS void LANGUAGE plpgsql AS $$
DECLARE exploration uuid;
BEGIN
    SELECT exploration_id INTO exploration FROM onmaru.discovery_runs WHERE id=p_run;
    IF exploration IS NULL THEN RETURN; END IF;
    PERFORM pg_advisory_xact_lock(hashtextextended(exploration::text,892));
    INSERT INTO onmaru.journey_turn_diagnostics(turn_id,run_id,member_id_hash,status,outcome,failure_code,finalized_at,created_at,step_summary,stage_latencies_ms,observed_at)
    SELECT t.id,r.id,
        CASE WHEN e.owner_member_id IS NOT NULL
             THEN encode(digest(e.owner_member_id::text || ':' || gen_random_uuid()::text,'sha256'),'hex') END,
        r.status::text,CASE WHEN r.outcome IN ('INITIAL_BOARD','NO_RESULTS','CLARIFICATION_REQUIRED') THEN r.outcome ELSE 'OTHER' END,
        CASE WHEN COALESCE(r.error_code,r.degraded_reason) IN ('AI_TIMEOUT','AI_SERVICE_UNAVAILABLE','AI_INVALID_RESPONSE','AI_QUOTA_EXCEEDED',
            'AI_CIRCUIT_OPEN','RUN_TIMEOUT','RUN_DEADLINE_EXCEEDED','RUN_LEASE_EXPIRED','CANCELLED') THEN COALESCE(r.error_code,r.degraded_reason)
            WHEN COALESCE(r.error_code,r.degraded_reason) IS NOT NULL THEN 'OTHER' END,
        CASE WHEN NOT p_backfill AND r.status IN ('COMPLETED','FAILED','CANCELLED') THEN clock_timestamp() END,t.created_at,
        jsonb_build_object('backendStage',COALESCE(r.stage,'UNKNOWN'),'backendStatus',r.status::text),
        CASE WHEN NOT p_backfill AND r.status IN ('COMPLETED','FAILED','CANCELLED') THEN jsonb_build_object('backendTotal',
            LEAST(300000,GREATEST(0,extract(epoch FROM (clock_timestamp()-COALESCE(r.started_at,r.created_at)))*1000))) ELSE '{}'::jsonb END,
        CASE WHEN p_backfill AND r.status IN ('COMPLETED','FAILED','CANCELLED') THEN clock_timestamp() END
    FROM onmaru.discovery_turns t JOIN onmaru.discovery_runs r ON r.id=t.run_id
    JOIN onmaru.discovery_explorations e ON e.id=t.exploration_id
    LEFT JOIN onmaru.identity_members m ON m.id=e.owner_member_id
    WHERE r.id=p_run AND t.created_at >= clock_timestamp()-interval '90 days' AND e.deleted_at IS NULL AND (e.owner_member_id IS NULL OR m.status='ACTIVE')
    ON CONFLICT(turn_id) DO UPDATE SET
        status=EXCLUDED.status,outcome=EXCLUDED.outcome,
        failure_code=COALESCE(EXCLUDED.failure_code,onmaru.journey_turn_diagnostics.failure_code),
        finalized_at=COALESCE(onmaru.journey_turn_diagnostics.finalized_at,EXCLUDED.finalized_at),
        step_summary=onmaru.journey_turn_diagnostics.step_summary || EXCLUDED.step_summary,
        stage_latencies_ms=onmaru.journey_turn_diagnostics.stage_latencies_ms || EXCLUDED.stage_latencies_ms;
END $$;
CREATE FUNCTION onmaru.journey_turn_diagnostic_trigger() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME='discovery_turns' THEN
        PERFORM onmaru.record_journey_turn_diagnostic(NEW.run_id);
    ELSIF NEW.status IN ('COMPLETED','FAILED','CANCELLED') AND OLD.status IS DISTINCT FROM NEW.status THEN
        PERFORM onmaru.record_journey_turn_diagnostic(NEW.id);
        UPDATE onmaru.journey_turn_diagnostics SET step_summary=step_summary ||
            jsonb_build_object('backendStage',COALESCE(OLD.stage,'UNKNOWN')) WHERE run_id=NEW.id;
    END IF;
    RETURN NEW;
EXCEPTION WHEN data_exception OR integrity_constraint_violation OR syntax_error_or_access_rule_violation OR raise_exception THEN
    -- Diagnostic-only subtransaction: preserve the run transition and admission settlement.
    -- Never include SQLERRM or identifiers; deletion/authorization triggers remain fail-closed.
    RAISE LOG 'journey_turn_diagnostics write_failed stage=lifecycle';
    RETURN NEW;
END $$;
CREATE TRIGGER journey_turn_diagnostic_insert AFTER INSERT ON onmaru.discovery_turns
    FOR EACH ROW EXECUTE FUNCTION onmaru.journey_turn_diagnostic_trigger();
CREATE TRIGGER journey_turn_diagnostic_terminal AFTER UPDATE OF status ON onmaru.discovery_runs
    FOR EACH ROW EXECUTE FUNCTION onmaru.journey_turn_diagnostic_trigger();

CREATE FUNCTION onmaru.delete_journey_diagnostics() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE exploration uuid;
BEGIN
    IF TG_TABLE_NAME='identity_members' THEN
        IF NEW.status='DELETING' THEN
            FOR exploration IN SELECT id FROM onmaru.discovery_explorations WHERE owner_member_id=NEW.id ORDER BY id LOOP
                PERFORM pg_advisory_xact_lock(hashtextextended(exploration::text,892));
            END LOOP;
            DELETE FROM onmaru.journey_turn_reactions x USING onmaru.discovery_turns t,onmaru.discovery_explorations e
                WHERE x.turn_id=t.id AND t.exploration_id=e.id AND e.owner_member_id=NEW.id;
            DELETE FROM onmaru.journey_turn_diagnostics x USING onmaru.discovery_turns t,onmaru.discovery_explorations e
                WHERE x.turn_id=t.id AND t.exploration_id=e.id AND e.owner_member_id=NEW.id;
        END IF;
    ELSIF NEW.deleted_at IS NOT NULL THEN
        PERFORM pg_advisory_xact_lock(hashtextextended(NEW.id::text,892));
        DELETE FROM onmaru.journey_turn_reactions x USING onmaru.discovery_turns t WHERE x.turn_id=t.id AND t.exploration_id=NEW.id;
        DELETE FROM onmaru.journey_turn_diagnostics x USING onmaru.discovery_turns t WHERE x.turn_id=t.id AND t.exploration_id=NEW.id;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER journey_diagnostics_delete_exploration AFTER UPDATE OF deleted_at ON onmaru.discovery_explorations
    FOR EACH ROW EXECUTE FUNCTION onmaru.delete_journey_diagnostics();
CREATE TRIGGER journey_diagnostics_delete_member AFTER UPDATE OF status ON onmaru.identity_members
    FOR EACH ROW EXECUTE FUNCTION onmaru.delete_journey_diagnostics();

-- Backfill only recent turn/run metadata; never recover question text from the raw turn query.
SELECT onmaru.record_journey_turn_diagnostic(run_id,true)
FROM (SELECT DISTINCT run_id FROM onmaru.discovery_turns WHERE run_id IS NOT NULL
      AND created_at >= clock_timestamp()-interval '90 days') recent;

INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('063','JOURNEY_TURN_DIAGNOSTICS',892,'턴 진단 및 개인정보를 포함하지 않는 사용자 반응 수집');
