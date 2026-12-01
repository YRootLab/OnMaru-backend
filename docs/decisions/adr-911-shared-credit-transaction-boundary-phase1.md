# ADR-911 Phase 1 transaction seam

Phase 1 introduces ConnectionScope and TransactionCoordinator ports only. Existing AdmissionStore, AdmissionService and JourneyWorkerQueue public APIs remain unchanged and continue using their current adapters; no controller, queue consumer, settlement or AI wire behavior changes are made. Phase 2 may bind these ports to a shared JDBC connection after compatibility and rollback tests are in place.

## Phase 2 contract (design gate; no implementation in this ADR revision)

The phase-2 journey is intentionally specified before wiring:

1. Create sequence: the controller passes a request idempotency key to a coordinator. Within one Spring transaction and one ConnectionScope, the coordinator performs idempotency lookup, existing Admission reservation/active-slot transition, monthly-credit reservation and durable mapping, and queue-intent insertion. A duplicate key returns the previously persisted outcome without another active-slot increment or credit debit.
2. Intent/consumer sequence: a consumer claims RESERVED or expired ENQUEUED intents with compare-and-set and a lease/attempt limit, creates or reuses the linked run, then marks the intent CONSUMED. Assistant terminal outcomes settle the mapped credit; timeout, server failure, authorization rejection, and validation rejection release it. Terminal transitions are idempotent no-ops when already terminal.
3. Ownership: the coordinator owns transaction begin/commit/rollback and is the only component allowed to pass a shared JDBC Connection to Connection-aware stores. Existing public store/service methods remain compatibility adapters with their historical transaction boundary and are not called from the coordinator path.
4. Recovery/invariants: a sweeper reclaims expired leases using the same CAS predicate while preserving #891 active-slot/refund semantics. Each intent has at most one linked run and ledger reservation via unique request/idempotency and run linkage; rollback leaves no orphan reservation, intent, or active slot.
5. Polling projection: polling reads run to intent/request to monthly-ledger mapping through a separate projection query. remainingMonthlyCredits, period, and next reset date are nullable additive fields; missing linkage preserves the legacy snapshot unchanged.

Phase 2 cannot start until red/green tests cover rollback, duplicate requests, concurrent claim/lease recovery, sweeper/refund compatibility, and projection nullability. No controller, queue, AI, or FE behavior changes in Phase 1.

## Migration and consumer contract (required before production wiring)

- `journey_queue_intents.id` is the immutable intent primary key. `member_id + request_id` and `member_id + idempotency_key` are unique; `run_id` is nullable while RESERVED and becomes a unique foreign key to `discovery_runs.id` only at CONSUMED (or an atomic RESERVED→ENQUEUED transition that creates the run). `monthly_ledger_id` is a foreign key to the single credit reservation.
- The coordinator owns writes to admission reservation/active counter, monthly credit reservation, queue intent and enqueue intent in one transaction. It must not call a store method that opens another connection. Existing public APIs remain adapters for legacy callers.
- Intent transitions are CAS guarded: RESERVED→ENQUEUED claims a lease and increments attempt; ENQUEUED→CONSUMED requires the lease owner and links exactly one run; ENQUEUED→FAILED records terminal failure. Heartbeat extends only the current owner lease. A sweeper may reclaim expired ENQUEUED rows with the same CAS predicate, bounded by the attempt limit.
- Enqueue failure or transaction rollback removes/reverts all rows in that transaction; no admission active slot, ledger reservation, or intent may remain orphaned. A worker crash leaves ENQUEUED with an expired lease for recovery, never a second run or second debit.
- Terminal ordering is settlement first, then admission release/refund according to #891 semantics: assistant response outcomes charge and retain the active reservation; timeout/server/authorization/validation failures release/refund exactly once. Replayed terminal events are no-ops by state CAS.
- Polling reads a separate run→intent→ledger projection. Missing linkage yields nullable additive credit fields and preserves the legacy snapshot; projection must not infer a debit from AI metadata.

The current implementation polls QUEUED `discovery_runs` directly and rejects enqueue, while V067 introduces a separate `journey_queue_intents` table. This mismatch is intentional until the migration upgrade test proves intent creation, run linkage, lease recovery and rollback from the previous baseline. Required red/green acceptance covers empty/previous-baseline upgrades, duplicate keys, concurrent CAS claims, crash recovery, orphan rollback, terminal settlement ordering, and null/non-null polling projection before any controller wiring is enabled.
