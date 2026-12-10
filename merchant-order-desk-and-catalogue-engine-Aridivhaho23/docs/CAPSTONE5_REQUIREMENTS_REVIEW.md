# Capstone 5 Requirements Review

## Implementation map

| Requirement | PayNest implementation | Review |
|---|---|---|
| Durable record with unique ID | `PaymentAttempt.recordId` maps the H2 identity primary key | Implemented |
| Idempotency key | `payment_attempts.idempotency_key` is `NOT NULL UNIQUE`; payload mismatch throws `IdempotencyConflictException` | Implemented |
| Transaction snapshot | `PaymentAttempt` stores order ID, amount, bank, creation time and payment method | Implemented cooperatively; no separate `TransactionRecord` class is needed |
| Lifecycle status | `AttemptStatus` defines allowed transitions and terminal states | Implemented |
| Routing/risk summary | Risk level, risk reasons in decision summary, selected provider and failure reason are persisted | Implemented |
| Pipeline orchestration | `ReliableTransactionPipeline.process` delegates to the routed lifecycle coordinator | Implemented |
| Risk evaluation | `RiskEvaluator` runs before provider execution; HIGH risk is held | Implemented |
| Provider execution | `PaymentProvider.process` runs only after routing selects an available provider and risk allows processing | Implemented |
| Durable persistence | JDBC `PaymentAttemptStore` and file-backed H2 | Implemented |
| At-least-once ingress / idempotency | Duplicate key returns the original attempt with `PipelineResult.duplicate=true`; no second provider/instrument invocation | Implemented within this service boundary |
| Failure policy | Provider/instrument exceptions and declines become terminal `FAILED`; HIGH risk becomes terminal `HELD` | Implemented; no automatic retry |
| Reporting | Persisted attempt count, attempted value, successful volume, failed count and status/provider aggregates | Implemented |
| End-of-day report | `generateForDay` uses a half-open day interval and explicit business zone | Implemented |
| DDL artifact | `src/main/resources/db/schema.sql` | Present |
| Runbook | README explains data location, clean reset and repeatable run | Present |
| Incident narrative | `docs/CAPSTONE5_INCIDENT_NARRATIVE.md` and README | Present |
| Verification | Regression tests cover duplicates, conflicts, transitions, provider/instrument failures and report boundaries | Added; full Maven execution still required |

## Important semantics

- `PaymentAttempt` is the cooperative extension of the transaction record model. It exposes both a database-generated `recordId` and a stable `idempotencyKey`.
- `totalAttemptedValue` is the sum of all persisted attempts, including failed and held attempts. It is not revenue.
- `successfulVolume` includes only records whose status is exactly `SUCCEEDED`.
- `failedAttempts` counts only `FAILED`; `HELD` is separately visible in the status breakdown.
- Same-key retries replay the original logical outcome. A different payload under the same key is rejected.
- The local H2 database cannot form a distributed transaction with a real processor. A crash after provider acceptance but before local commit requires reconciliation. The README does not claim exactly-once delivery across that external boundary.

## Verification status

The uploaded archive contained prior Surefire XML reports showing 119 tests, 0 failures, 0 errors and 0 skipped. Those reports predate the corrections in this addendum. The current environment has Java 21 but does not have Maven installed, so a fresh `mvn clean test` could not be run here. Main source and all test source files compile with Java 21; the user must run the full Maven suite after extracting the corrected ZIP.
