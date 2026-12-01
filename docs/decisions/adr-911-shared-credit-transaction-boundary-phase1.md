# ADR-911 Phase 1 transaction seam

Phase 1 introduces `ConnectionScope` and `TransactionCoordinator` ports only. Existing AdmissionStore, AdmissionService and JourneyWorkerQueue public APIs remain unchanged and continue using their current adapters; no controller, queue consumer, settlement or AI wire behavior changes are made. Phase 2 may bind these ports to a shared JDBC connection after compatibility and rollback tests are in place.
