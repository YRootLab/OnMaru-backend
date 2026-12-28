CREATE TABLE onmaru.planner_turns (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 owner_id uuid NOT NULL REFERENCES onmaru.identity_members(id) ON DELETE CASCADE,
 plan_id uuid NOT NULL REFERENCES onmaru.trip_plans(id) ON DELETE CASCADE,
 thread_id uuid NOT NULL, op_id uuid NOT NULL, day_id uuid NOT NULL,
 fingerprint bytea NOT NULL, question varchar(500) NOT NULL CHECK(btrim(question)<>''),
 state text NOT NULL CHECK(state IN ('RUNNING','DONE','FAILED')),
 response jsonb, created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(owner_id,plan_id,op_id),
 CHECK ((state='DONE')=(response IS NOT NULL))
);
CREATE INDEX planner_history ON onmaru.planner_turns(owner_id,plan_id,thread_id,id DESC);
CREATE INDEX planner_turn_budget ON onmaru.planner_turns(owner_id,created_at DESC);
CREATE UNIQUE INDEX planner_turn_active ON onmaru.planner_turns(owner_id,plan_id,thread_id) WHERE state='RUNNING';
