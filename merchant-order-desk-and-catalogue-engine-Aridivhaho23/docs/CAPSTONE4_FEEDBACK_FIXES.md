# Capstone 4 Feedback Fixes

This addendum records the corrections made in the integrated PayNest project.

## 1. Missing bank-support rule — fail closed

`DefaultRoutingEngine` now validates its rule configuration when the engine is constructed. Every provider declared in `RoutingConfig` must have at least one `BankSupportRule`. If a provider has an amount rule but no bank-support rule, construction fails with an `IllegalArgumentException` naming the missing provider. This prevents an incomplete rule set from authorising a route and makes the defect visible at startup rather than during a payment.

Regression evidence: `RoutingPolicyTest.engineRejectsConfiguredProviderWithAmountRuleButNoBankSupportRule`.

## 2. Final checkout outcome audit

The routed pipeline persists the terminal `SUCCEEDED`, `FAILED` or `HELD` transition after risk, routing, provider and payment-instrument processing. `JdbcPaymentAttemptStore` writes the state change and corresponding `payment_attempt_events` row in the same JDBC transaction. The final event is tied to the idempotency key and records the routing/risk context together with the final outcome reason. `PaymentAttemptStore.findEventsByKey()` makes this evidence available to support and tests.

Regression evidence: persistence tests assert that the final event is tied to the attempt and has the expected terminal status. Provider/instrument exceptions are converted to a persisted `FAILED` state when the database remains available.

## 3. README and executable unsupported-bank example

The submitted archive did not contain the earlier `ZZ_BANK` / `ARI_BANK` / `11:00` sample or a `RoutingDemo` class, so that exact mismatch could not be reproduced from this version. The current configuration and tests use `CAPITEC` as an unsupported-bank example. The application demo now executes both a supported `ABSA` route and an unsupported `CAPITEC` route, and the README describes those same executable scenarios.

The original Capstone 1 domain classes and Capstone 3 payment rails are retained.
