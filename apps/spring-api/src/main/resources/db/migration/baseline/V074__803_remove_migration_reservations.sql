-- Issue #803: Flyway history is the sole execution migration registry.
SET lock_timeout = '5s';
DROP TABLE onmaru_registry.migration_version_reservations;
RESET lock_timeout;
