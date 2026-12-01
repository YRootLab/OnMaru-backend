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
