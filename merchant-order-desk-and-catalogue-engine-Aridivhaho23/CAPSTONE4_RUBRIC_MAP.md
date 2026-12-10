# Capstone 4 — Rubric Evidence Map

| Criterion | Implementation evidence | Verification / demonstration |
|---|---|---|
| Architecture & reliability (25%) | `PaymentAttemptStore` port; `JdbcPaymentAttemptStore` adapter; `Database` boundary; distinct checkout, risk, routing, persistence and reporting stages; every configured provider must declare a `BankSupportRule` | `DefaultRoutingEngine` rejects incomplete provider rules at construction; reporting reads persisted rows; README explains single-node and future shared-database layering |
| Correctness & business rules (30%) | Unique idempotency key; payload conflict detection; `AttemptStatus` transition rules; optimistic conditional update; status + final outcome event in one DB transaction | Tests cover duplicate key, conflicting payload, illegal transition, successful replay, provider outage and payment-instrument exception |
| Testing & verification (20%) | JUnit 5 regression and persistence tests | Store tests, missing-bank-rule test, routed failure tests, duplicate replay identity test, report fixture and end-of-day boundary test, existing Capstone 1/3 regression tests |
| Operational realism (15%) | `src/main/resources/db/schema.sql`; schema version; indexes; ignored local H2 data directory | README has clean DB commands, environment override and reproducible report procedure |
| Documentation & communication (10%) | README architecture, lifecycle, idempotency contract, failure policy, schema explanation and incident narrative | Duplicate POST storm/recovery narrative and explicit external processor concurrency limitation |

## Assessment caveat

The local H2 database demonstrates durable single-node persistence for coursework. It is not production HA. The external processor and customer payment rails are simulations. A real integration needs processor-side idempotency, reconciliation for uncertain outcomes, managed database operations, backups and monitoring.
