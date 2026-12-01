-- onmaru-checksum: admission-monthly-ledger-mapping-v066-20261201
-- Keep #891 admission settlement authoritative while linking exactly one monthly ledger row.
ALTER TABLE onmaru.operations_admission_reservations
    ADD COLUMN monthly_ledger_id uuid,
    ADD COLUMN request_id varchar;
ALTER TABLE onmaru.operations_admission_reservations
    ADD CONSTRAINT operations_admission_monthly_ledger_fk
    FOREIGN KEY (monthly_ledger_id) REFERENCES onmaru.journey_ai_credit_ledger(id);
CREATE UNIQUE INDEX operations_admission_monthly_ledger_unique
    ON onmaru.operations_admission_reservations(monthly_ledger_id)
    WHERE monthly_ledger_id IS NOT NULL;
CREATE UNIQUE INDEX operations_admission_request_id_unique
    ON onmaru.operations_admission_reservations(scope_key, request_id)
    WHERE request_id IS NOT NULL;
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('066','ADMISSION_MONTHLY_LEDGER_MAPPING',897,'기존 AI 예약과 월간 원장 단일 매핑');
