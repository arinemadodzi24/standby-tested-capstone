# PayNest: Merchant Order Desk, Catalogue Engine and Payment Rails

## Overview

PayNest is a small Java application developed for an early-stage South African fintech scenario.

- **Capstone 1** covers products, customers, orders with line items, and order totals. It calculates the subtotal, 15% VAT and grand total, then prints an order summary.
- **Capstone 3** builds on that foundation by adding interchangeable payment methods.
- **Capstone 4** adds configurable provider routing, bank-support and amount rules, risk assessment and an auditable routing decision.
- **Capstone 5** extends the routed checkout into a durable transaction lifecycle with H2 persistence, idempotency, explicit status transitions and database-backed operational reporting.

## Project Structure

```text
java/
├── pom.xml
└── src/
    ├── main/java/com/paynest/
    │   ├── app/
    │   │   └── PayNestApplication
    │   ├── checkout/
    │   │   └── CheckoutService
    │   ├── domain/
    │   │   ├── Customer
    │   │   ├── InsufficientStockException
    │   │   ├── Order
    │   │   ├── OrderItem
    │   │   ├── PaymentStatus
    │   │   └── Product
    │   ├── persistence/
    │   │   ├── Database
    │   │   ├── PaymentAttemptStore / JdbcPaymentAttemptStore
    │   │   ├── JdbcTransactionHistory
    │   │   ├── AttemptStatus / PaymentAttempt / PaymentAttemptEvent / PipelineResult
    │   │   └── PaymentAttemptReportingService
    │   ├── reliability/
    │   │   └── ReliableTransactionPipeline
    │   ├── payment/
    │   │   ├── PaymentMethod
    │   │   ├── PaymentProcessing
    │   │   ├── PaymentProcessor
    │   │   └── rails/
    │   │       ├── AbstractPaymentMethod
    │   │       ├── BitcoinExchangeRate
    │   │       ├── BitcoinPayment
    │   │       ├── BuyNowPayLaterPayment
    │   │       ├── CardDetails
    │   │       ├── CardPayment
    │   │       ├── CardScheme
    │   │       ├── EftMode
    │   │       ├── EftPayment
    │   │       ├── Refundable
    │   │       ├── SplitPayment
    │   │       ├── VoucherPayment
    │   │       └── WalletPayment
    │   ├── service/
    │   │   ├── OrderService
    │   │   └── OrderSummaryPrinter
    │   └── shared/
    │       └── RandFormat
    └── test/java/com/paynest/
        └── mirrors the main source packages
```

## Features

### Capstone 1

- Products have an ID, name, price and stock quantity. Product data is validated, and stock cannot be negative.
- Customers have validated email addresses.
- Orders can contain multiple line items. Stock is checked and reduced when an item is added to an order.
- The order subtotal, 15% VAT and grand total are calculated using `BigDecimal`, with `RoundingMode.HALF_UP` and two decimal places.
- `OrderSummaryPrinter` produces a formatted order summary. Currency formatting uses `Locale.US` to keep the decimal separator consistent across computers.

### Capstone 3

- `PaymentMethod` defines the common payment contract: `boolean processPayment(double amount)` and `String getPaymentType()`.
- `AbstractPaymentMethod` provides shared payment-label handling and amount validation. Individual payment classes implement their own payment rules.
- The application demonstrates seven payment options: `CardPayment`, `EftPayment`, `WalletPayment`, `VoucherPayment`, `BitcoinPayment`, `BuyNowPayLaterPayment` and `SplitPayment`.
- `EftPayment` runs in one of two `EftMode` values, `STANDARD` (the default) or `INSTANT`. The payment label stays `EFT` in both, and the demonstration runs both modes.
- `SplitPayment` is a composite payment method that combines allocations across multiple payment instruments.
- Card details are validated for card number format, Luhn checksum, supported network, expiry date and CVV. Only the last four card-number digits are retained.
- `CheckoutService` coordinates checkout, while `PaymentProcessor` processes the selected `PaymentMethod`. The `Order` class remains responsible for order state and totals.
- Voucher payments check the available voucher balance before redemption.
- Bitcoin payments convert the Rand order total using an injected ZAR-per-BTC quote provider. The demonstration uses a simulated quote, not a live market rate.
- `Refundable` is a separate capability implemented by card, wallet and voucher payments. The simulation tracks successful charges and prevents refunds beyond the remaining refundable amount. Bitcoin, EFT and buy-now-pay-later payments do not implement this interface.
- `CheckoutService` receives the `PaymentProcessing` abstraction through its constructor. This keeps checkout independent of the concrete payment processor.
- Split payment accepts refundable payment instruments and compensates earlier successful allocations in reverse order if a later allocation fails.
- Failure scenarios include insufficient wallet or voucher balances, invalid amounts, a missing payment method, a payment method that throws an exception, an empty order, duplicate payment attempts, split-allocation mismatches, BNPL credit-limit failures and refund-limit violations.
- `PaymentStatus` represents an order's payment state: `UNPAID`, `PAYMENT_FAILED` or `PAID`. `Order.getPaymentStatus()` exposes the state, while `isPaid()` remains available as a convenience method.
- `PayNestApplication` prints the summary for order #1 and passes that same order to the first demonstration checkout. The remaining payment demonstrations use fresh orders so that an order is not charged more than once.

## How to Test

Requires Java 21 and Maven.

After extracting the ZIP file, open a terminal in the extracted `test1` folder. Run:

```bash
cd merchant-order-desk-and-catalogue-engine-Aridivhaho23/java
mvn clean test
```

Alternatively, from the folder above `test1`, use:

```bash
cd test1/merchant-order-desk-and-catalogue-engine-Aridivhaho23/java
mvn clean test
```

## How to Run

From the `java` directory, run:

```bash
mvn exec:java
```

The application builds order #1, prints its summary and passes that same `Order` object to the first demonstration checkout. The first payment demonstration uses a card, so the completion message should identify order #1 and show the same grand total as the summary. Each subsequent payment demonstration uses a newly created order. The application also demonstrates rejection of invalid card details.

## Why the Payment Interface Matters

`CheckoutService` works with the `PaymentMethod` interface instead of checking for specific payment classes. Each payment class provides its own implementation of `processPayment()`, and Java selects the correct implementation at runtime through polymorphism.

When a new payment method is introduced, the usual extension is to create a new class that implements `PaymentMethod` and provide that object to checkout. Checkout does not need another `if` or `switch` branch for the new payment type, and the `Order` class does not need to be changed.

## Refund Design and Real-World Behaviour

`Refundable` is a separate capability rather than part of the `PaymentMethod` contract. Card, wallet and voucher payment classes implement it. The simulation tracks successful charges and prevents refunds above the remaining refundable amount.

In a real card-payment system, the processor or acquirer must process a refund against the original transaction. The application would need to retain the transaction reference and follow the relevant card-scheme and provider rules. A wallet refund is credited back to the same wallet, subject to its ledger and applicable terms. This sample restores voucher value to the same simulated voucher balance; real voucher refunds depend on the voucher terms and applicable consumer law.

EFT returns are generally handled through bank or payment-provider processes and are not guaranteed by a generic application-level reversal method. Bitcoin transactions are generally irreversible once confirmed. A Bitcoin refund is a separate outgoing transaction, not a reversal of the original transfer, so `BitcoinPayment` does not implement `Refundable`.

`BitcoinExchangeRate` supplies the ZAR value of one BTC. A production implementation would need a trusted provider quote with a timestamp and expiry, handling for quote changes and network fees, and a policy for the required blockchain confirmations. This project only simulates the payment request; it does not connect to a wallet, exchange, card processor or blockchain.

## Business Rules

- The amount charged at checkout is the order grand total (subtotal plus VAT), calculated by `Order.calculateTotalInclVat()`. The printed summary uses the same total calculation.
- The payment contract accepts a `double`, as specified in the project brief. The Capstone 1 total is calculated as a `BigDecimal` and converted to `double` in one place: `CheckoutService.checkout()`.
- Amounts are formatted with two decimal places and a consistent decimal separator, for example `R18457.50`.
- A failed payment leaves the order unpaid and available for another payment attempt.
- A paid order cannot be charged again, and its items can no longer be changed.

## Known Limitations

- Payment rails are simulations. The application does not connect to a bank, card network or payment gateway. Do not use real card details.
- Stock is reduced when an item is added to an order and is not automatically restored if the order is abandoned.
- `double` cannot represent all decimal monetary values exactly. It is used for payment processing because the project brief specifies it; a production financial application should use an appropriate decimal-money representation throughout.

## Author

**Name:** Aridivhaho Junior Nemadodzi

**Coursework:** Capstone 1, 3, 4 and 5 — Java Programming

## Academic Use

This project was developed for educational purposes as part of a Java programming capstone assessment.

---

## Capstone 4 — Smart Rails Selection and Transaction Risk

Capstone 4 is integrated into this repository. The original Capstone 1 domain model and Capstone 3 payment rails remain in place. The new routing layer selects an upstream processor (Provider A or Provider B); it does not replace the customer's payment instrument (`CardPayment`, `EftPayment`, `VoucherPayment`, `BitcoinPayment`, etc.).

### New packages

```text
com/paynest/
├── config/RoutingConfig.java
├── domain/Transaction.java                 # BigDecimal amount, bank, Instant timestamp
├── providers/                              # ProviderA, ProviderB, provider exceptions
├── risk/                                   # RiskConfig, RiskEvaluator, history and assessment
├── routing/                                # RoutingEngine, RouteDecision, DecisionLogger
└── rules/                                  # AmountRoutingRule, BankSupportRule, FallbackRule
```

`RoutedPaymentProcessing` adapts the new Capstone 4 services to the existing Capstone 3 `PaymentProcessing` abstraction. `CheckoutService.checkout(order, method, bankIdentifier)` is the bank-aware entry point. The original two-argument checkout method remains available and existing payment tests/flows are preserved. The Capstone 4 terminal status transition is persisted as a final audit event linked to the idempotency key, after provider and payment-instrument outcomes are known.

### Routing policy and deterministic ordering

- Lower `RoutingRule.priority()` numbers execute first. The configured demo priorities are bank support `10`, amount qualification `20`, and fallback `100`.
- A primary provider qualifies only when BOTH its bank-support rule and its amount rule match.
- If multiple providers qualify, `RoutingConfig.providerPriority()` resolves the tie. The demo order is Provider A, then Provider B. This is explicit configuration, not an accidental first item in a list.
- Every configured provider must have an explicit `BankSupportRule`; `DefaultRoutingEngine` rejects incomplete rule sets at construction time. A provider with only an amount rule cannot be wired into a live routing engine.
- Unsupported bank means no provider and `fallbackUsed=false`, even if a fallback rule exists.
- Fallback is evaluated only when the bank is known but no primary provider can be selected. It sets `fallbackUsed=true` only when the configured fallback provider is actually available and selected.
- Provider availability and simulated declines are explicit operational states. `ProviderUnavailableException` and `ProviderDeclinedException` are typed failures. No real bank or payment network is contacted.

### Demo routing configuration

| Provider | Supported banks | Amount range | Purpose |
|---|---|---:|---|
| Provider A | ABSA, FNB, NEDBANK, STANDARD_BANK | R0.01–R1,000.00 | Lower-value / economical route |
| Provider B | ABSA, FNB, STANDARD_BANK | R1,000.01–R100,000.00 | Higher-value route |
| Fallback | Provider A | For any bank Provider A supports | Used only after primary selection fails |

These are demonstration policies, not claims about real banks or processors. Change them centrally in `RoutingConfig.demoDefaults()` or supply a different `RoutingConfig`; do not scatter thresholds across rule classes.

### Risk policy

`BasicRiskEvaluator` assigns a level using two explainable signals: transaction amount and the number of attempts for the same bank in the preceding ten minutes (including the current attempt).

| Level | Amount signal | Frequency signal |
|---|---|---|
| LOW | Below R5,000 | Fewer than 3 attempts / 10 minutes |
| MEDIUM | At least R5,000 | At least 3 attempts / 10 minutes |
| HIGH | At least R20,000 | At least 5 attempts / 10 minutes |

The highest applicable level wins. Thresholds and window are held in `RiskConfig`. The current demo policy holds HIGH-risk attempts for review before calling either the upstream provider or the Capstone 3 payment instrument. LOW and MEDIUM attempts continue to routing. Every attempt is recorded in `TransactionHistory`, including a held attempt. The application demonstration uses `JdbcTransactionHistory`, backed by the same local H2 database as payment attempts. It runs both a supported `ABSA` route and an unsupported `CAPITEC` route, matching the decision traces below. `InMemoryTransactionHistory` remains available as a lightweight adapter for isolated policy tests.

### Decision trace examples

**1. Low amount**

Input: `R250.00`, bank `ABSA`.

- `BANK_PROVIDERA=MATCH`, `BANK_PROVIDERB=MATCH`
- `AMOUNT_PROVIDERA=MATCH`, `AMOUNT_PROVIDERB=NO_MATCH`
- Selected: Provider A; `fallbackUsed=false`.

**2. Unsupported bank**

Input: `R250.00`, bank `CAPITEC`.

- Both provider bank-support rules return `NO_MATCH`.
- No provider is selected; `fallbackUsed=false`.
- Reason explicitly names `CAPITEC`. Fallback is not considered for unsupported banks.

**3. Fallback**

Input: `R2,500.00`, bank `NEDBANK`.

- Provider A bank support matches but its amount rule does not.
- Provider B does not support NEDBANK.
- The bank is supported by the system, so fallback selects Provider A; `fallbackUsed=true`.

### Audit output

A route decision prints one structured line with selected provider, fallback flag, the ordered rule trace, and the human-readable reason, for example:

```text
[ROUTING] provider=ProviderA fallback=false rules=[BANK_PROVIDERA=MATCH, BANK_PROVIDERB=MATCH, AMOUNT_PROVIDERA=MATCH, AMOUNT_PROVIDERB=NO_MATCH] reason="Selected ProviderA because its bank-support and amount rules matched; provider priority resolved any conflict."
```

Risk output is separately logged with the level and the exact signals that produced it. `RouteDecision` retains its rule trace and reason so tests and callers can inspect the decision without parsing console output.

### Verification

Run from the `java` directory:

```bash
mvn clean test
mvn exec:java
```

The added tests cover low/high amount selection, exact amount boundaries, unsupported bank, fallback, provider unavailability, typed decline, amount-based risk, velocity-based risk, and bank-aware checkout integration. The existing Capstone 1 and Capstone 3 tests remain in `src/test/java`.

### Extension point: Provider C

To add Provider C, implement `PaymentProvider` (or extend `BasePaymentProvider`), add its bank/amount policy and provider-priority position to `RoutingConfig`, and register its `BankSupportRule` and `AmountRoutingRule`. `DefaultRoutingEngine`, `CheckoutService`, `Order`, and the Capstone 3 payment method classes do not need provider-specific branches.


## Capstone 4 — Persistence, Idempotency, Reporting and Operations (Rubric Alignment)

This section addresses the supplied Capstone 4 rubric's persistence and operational criteria while retaining the smart-rails and transaction-risk features above.

### Processing stages and persistence boundary

The routed checkout pipeline is deliberately separated into stages:

1. `CheckoutService` validates the order and supplies its authoritative `BigDecimal` total, bank, order ID and caller-provided idempotency key.
2. `PaymentAttemptStore.createIfAbsent()` creates a durable `RECEIVED` attempt or returns the existing attempt for a duplicate key.
3. `RiskEvaluator` assigns a risk level using the configured amount and persisted bank-velocity history.
4. `RoutingEngine` chooses a provider and retains the rule trace and explanation.
5. The upstream provider simulation and existing Capstone 3 payment instrument are executed.
6. The attempt status and audit event are persisted together.
7. `PaymentAttemptReportingService` reads stored rows to produce the report; it does not use hard-coded counters or test fixtures.

`PaymentAttemptStore` is the persistence port. `JdbcPaymentAttemptStore` is the H2/JDBC adapter. Services depend on the port rather than directly on SQL. `Database` is the connection/schema boundary. This is a single-node embedded deployment today, but a future adapter can use a managed relational database without changing the checkout and reporting contracts.

### Idempotency contract

The caller must reuse the same idempotency key when retrying the same logical POST/payment request. The database has a `UNIQUE` constraint on `payment_attempts.idempotency_key`, which is the final duplicate guard.

- First request: creates one attempt and continues processing.
- Same key + same order, amount, bank and payment method: returns the original attempt/result. It does not call the provider or charge the customer instrument again.
- Same key + different business payload: throws `IdempotencyConflictException`; the key cannot be repurposed.
- If a concurrent duplicate arrives while the first request is still `RECEIVED`, `RISK_REVIEW`, `ROUTING` or `PROCESSING`, it is not executed again. The current boolean checkout adapter returns `false` for a non-terminal/in-progress replay; an API layer should inspect the persisted status and return an explicit in-progress response (for example HTTP 202) rather than treating it as a final decline.
- A failed or held attempt is replayed as failed/held for that key. A new, intentional payment attempt must use a new key.

Example checkout call:

```java
boolean paid = checkoutService.checkout(
    order,
    new EftPayment(),
    "ABSA",
    "order-104-payment-attempt-1"
);
```

Do not generate a new key for every HTTP retry. In a web/API adapter, the key normally comes from the caller's `Idempotency-Key` header and is passed unchanged into this service.

### Status lifecycle and failure behaviour

| Current status | Allowed next status | Meaning |
|---|---|---|
| `RECEIVED` | `RISK_REVIEW`, `FAILED` | Request accepted and validated |
| `RISK_REVIEW` | `ROUTING`, `HELD`, `FAILED` | Risk accepted, held or evaluation failed |
| `ROUTING` | `PROCESSING`, `FAILED` | Provider selected or no usable provider |
| `PROCESSING` | `SUCCEEDED`, `FAILED` | Payment instrument succeeded or failed |
| `SUCCEEDED`, `FAILED`, `HELD` | None | Terminal states |

`JdbcPaymentAttemptStore.transition()` rejects illegal transitions. The update is conditional on the previous status (`WHERE idempotency_key=? AND status=?`) and increments a version column. The status update and matching audit-event insert occur in one JDBC transaction. A provider outage, provider decline, unavailable route, high-risk hold or payment-instrument decline is recorded with an explicit status/reason rather than silently ignored.

### Schema and data hygiene

The authoritative DDL is `src/main/resources/db/schema.sql`. It defines:

- `payment_attempts`: one row per idempotency key, with a database identity, order/transaction snapshot fields, lifecycle status, risk, provider, payment method and decision/failure reasons.
- `payment_attempt_events`: append-only lifecycle trace rows, including the terminal checkout outcome, linked to the same idempotency key. `PaymentAttemptStore.findEventsByKey()` exposes the trace for support and tests.
- `transaction_velocity_events`: durable bank-scoped history used by risk evaluation.
- `schema_version`: records the current schema version.

Indexes support time-based reporting, status filtering and bank-velocity lookups. H2 stores its local database under `data/paynest.mv.db` by default. Runtime database files are excluded from version control (`**/data/`, `*.mv.db`, `*.trace.db`). Do not commit customer/payment data or generated database files.

The location can be changed without editing code:

```bash
PAYNEST_DB_DIR=./data-demo mvn exec:java
```

On Windows PowerShell:

```powershell
$env:PAYNEST_DB_DIR = ".\data-demo"
mvn exec:java
```

### Reporting from persisted rows

`PaymentAttemptReportingService` calls `PaymentAttemptStore.findAll()` and computes attempt count, attempted value, counts by lifecycle status and counts by selected provider. It reports actual persisted rows, including unsuccessful/held attempts, so totals represent attempts rather than only successful revenue. Reporting tests insert fixture rows through the store and assert the aggregates.

### Verification

Run the full suite from the `java` directory:

```bash
mvn clean test
```

The Capstone 4/5 persistence tests cover:

- duplicate idempotency key returns one existing row;
- key reuse with a different order/amount/bank/payment method is rejected;
- illegal lifecycle transitions fail;
- successful duplicate requests do not charge the payment instrument twice;
- provider outage is persisted as `FAILED` and a duplicate request does not reprocess it;
- reporting aggregates are calculated from persisted fixture rows;
- successful volume excludes `FAILED` and `HELD` rows, while attempted value is separately identified;
- the pipeline result exposes `duplicate=true` and the same stable record ID on a replay;
- a configured provider missing its bank-support rule is rejected before routing.

The original Capstone 1 and Capstone 3 tests remain in place as regression coverage.

### Runbook: clean database and reproducible report

1. Stop the application so H2 releases the file lock.
2. Preserve a copy of the current `data/` directory if the records are needed for investigation.
3. For a clean demonstration, remove the local database files (not the source schema):

Linux/macOS:

```bash
rm -f data/paynest.mv.db data/paynest.trace.db data/paynest.lock.db
```

Windows PowerShell:

```powershell
Remove-Item .\data\paynest.mv.db, .\data\paynest.trace.db, .\data\paynest.lock.db -ErrorAction SilentlyContinue
```

4. Run `mvn clean test`.
5. Run `mvn exec:java`. The application recreates the schema, inserts its demonstration attempt if the stable demo key is new, and prints a report from the database.
6. Run `mvn exec:java` again. The same demo idempotency key reuses the original result, so it does not create a second charge/attempt. The report remains reproducible.

For an isolated clean run without deleting existing records, set `PAYNEST_DB_DIR` to a new directory before starting the application.

### Incident narrative: duplicate POST storm and recovery

**Incident:** A client retries the same checkout POST repeatedly after a timeout. Without idempotency, every retry could create another payment attempt and charge the customer more than once.

**Detection:** The unique idempotency-key constraint allows only one attempt row. Subsequent requests with the same key and same payload are logged as `[IDEMPOTENCY_REPLAY]` and receive the stored outcome. Reuse of the key with a different payload is rejected as an idempotency conflict.

**Containment:** The application does not re-run routing, call the provider or invoke the payment instrument for an existing key. Status transitions are guarded and audit events are committed with each transition.

**Recovery:** Operations inspect the attempt row and its event history, compare the provider outcome, and use the persisted report to identify attempts by status/provider. If the outcome is uncertain after a process crash, operations must reconcile with the upstream processor before initiating a new payment with a new key.

**Prevention:** Clients persist and reuse the idempotency key for retries; database uniqueness remains the final guard; tests reproduce duplicate submissions and provider failure.

### Concurrency and transactional trade-off

The database provides a unique-key constraint for competing inserts and a conditional status update/version check for competing transitions. The lifecycle update and audit event are atomic within the local database transaction. This provides a clear single-database consistency boundary and a path to a multi-instance deployment using a shared relational database.

There is no distributed transaction spanning H2 and an external payment processor. The current providers and payment rails are simulations. In a real integration, the same idempotency key must also be passed to the processor where supported, and an outbox/reconciliation process is required for the crash window between a provider accepting a payment and the local success status being committed. The project does not claim exactly-once delivery across an external network.

### Current deployment boundary

This submission uses an embedded H2 file database for a reproducible, single-node coursework deployment. It demonstrates persistence, idempotency, status integrity, audit events, report reproducibility and operational recovery. It is not a claim of production high availability; future HA would use a shared managed database, connection pooling, backups, monitoring and provider-side idempotency/reconciliation.


---

## Capstone 5 — Reliable Transaction Lifecycle

Capstone 5 extends the Capstone 4 routing flow rather than replacing it. The durable `PaymentAttempt` record is the cooperative transaction record for this project: it has a database-generated `recordId`, a unique caller-supplied `idempotencyKey`, a snapshot of the order ID, amount, bank, creation time and payment method, lifecycle status, risk level, selected provider, routing decision summary and failure reason.

### Pipeline orchestration

`com.paynest.reliability.ReliableTransactionPipeline#process(...)` is the named Capstone 5 entry point. It delegates to `RoutedPaymentProcessing`, which coordinates the existing `RiskEvaluator`, `RoutingEngine`, `PaymentProvider#process`, payment instrument and `PaymentAttemptStore`. The store is a persistence port; `JdbcPaymentAttemptStore` is the H2 JDBC implementation. The application wires the reliable pipeline into `CheckoutService`.

The pipeline order is:

1. Validate the request and insert one `RECEIVED` record using the idempotency key.
2. Assess risk and persist the velocity event.
3. Hold a HIGH-risk transaction, or move an accepted transaction to routing.
4. Select a provider using Capstone 4 bank/amount rules.
5. Move to `PROCESSING`, execute the provider simulation and payment instrument.
6. Persist the terminal `SUCCEEDED` or `FAILED` outcome. The terminal transition and its audit event are written in one database transaction.

`PipelineResult` exposes `successful`, `duplicate` and the persisted `PaymentAttempt`. Existing boolean checkout methods remain as compatibility adapters. `PaymentAttemptStore.findEventsByKey()` returns the append-only status history, including the final success/failure outcome and its reason, tied to the idempotency key.

### Idempotency and failure policy

Ingress is at least once: callers may submit the same logical payment more than once. The database unique constraint on `payment_attempts.idempotency_key` ensures one durable record per key. A retry with the same key and same business payload replays the stored outcome and does not re-run routing, provider processing or the payment instrument. A key reused with a different order, amount, bank or payment method raises `IdempotencyConflictException`.

Provider declines, provider outages, instrument declines and processing exceptions are terminal `FAILED` outcomes in this simplified policy; HIGH risk is terminal `HELD`. There is no automatic retry of a terminal attempt. A caller must reuse the same key to retrieve the original outcome. A genuinely new attempt requires a new key after the prior outcome has been reconciled. A duplicate received while the first request is still processing receives the existing in-progress record; the compatibility boolean adapter returns false for that non-success state, while `PipelineResult` exposes the record and duplicate flag so an API adapter can return an explicit in-progress response.

The local database and an external processor cannot participate in one distributed transaction. If a process stops after an external provider has accepted a payment but before the terminal status is committed, the row may remain `PROCESSING`. Operations must reconcile that key with the processor before retrying with a new key. This project therefore demonstrates exactly-once business effect within the local service boundary for ordinary retries, not exactly-once delivery across an external network or crash window. A production implementation would also pass the key to the provider and use an outbox/reconciliation workflow.

### Reporting definitions

`PaymentAttemptReportingService` reads persisted rows only:

- **Attempts / throughput:** number of payment-attempt rows.
- **Attempted value:** sum of the Rand amounts for all persisted attempts, including failed and held attempts. This is operational throughput, not revenue.
- **Successful volume:** sum of amounts for rows whose status is exactly `SUCCEEDED`.
- **Failures:** count of rows whose status is exactly `FAILED`. `HELD` is reported separately and is not silently counted as a provider failure.
- **Status/provider breakdown:** counts grouped by persisted lifecycle status and selected provider.
- **End-of-day window:** `generateForDay(LocalDate, ZoneId)` and `renderForDay(...)` filter persisted attempt creation timestamps using an explicit business time zone (the PayNest example uses `Africa/Johannesburg`).

Consequently, a row marked `FAILED` can never contribute to successful volume. The reporting fixture test includes one successful, one held and one failed record to prove this separation.

### Schema, runbook and data reset

The applied DDL is `src/main/resources/db/schema.sql`. It defines the identity primary key, unique idempotency key, payment-attempt snapshot fields, status/audit-event table, bank velocity history and supporting indexes. The current schema version is 1; this update did not require a DDL migration because the identity column was already present and is now mapped into the Java record.

The default H2 files are created under `java/data/` (`paynest.mv.db` and optional trace/lock files). This directory is gitignored and is not included as runtime data in the source archive. To reset a local development database, stop the application first, then remove the files:

Linux/macOS:

```bash
rm -f data/paynest.mv.db data/paynest.trace.db data/paynest.lock.db
```

Windows PowerShell:

```powershell
Remove-Item .\\data\\paynest.mv.db, .\\data\\paynest.trace.db, .\\data\\paynest.lock.db -ErrorAction SilentlyContinue
```

Then run:

```bash
mvn clean test
mvn exec:java
```

For a separate clean run without deleting existing data, set `PAYNEST_DB_DIR` to a new directory before running the application.

### Incident narrative — duplicate POST storm at `/pay`

A partner sends a payment POST to `/pay`, times out before receiving the response, and retries the same request several times. Each retry carries the same `Idempotency-Key`. The first request inserts the unique `payment_attempts` row and begins the lifecycle. Concurrent or later retries collide with the database unique constraint, load the original record and return a duplicate `PipelineResult`; they do not call the routing engine, provider or payment instrument again. If the payload differs while the key is reused, the service rejects the request as an idempotency conflict.

Operations can inspect the record ID, idempotency key, status, risk level, provider, routing summary and lifecycle event rows to explain what happened. A `FAILED` row contributes to the failure count and attempted value but never to successful volume. If the row remains `PROCESSING` after a process crash, operations reconcile the provider outcome before authorising a new attempt. Once the first request has a terminal status, all same-key retries replay that status. The database-backed report therefore remains consistent across application restarts and does not depend on a developer's in-memory state.
