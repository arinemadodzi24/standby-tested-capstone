# Incident Narrative — Duplicate POST Storm at `/pay`

At the start of the business day, a payment partner sends a valid checkout POST to PayNest's `/pay` endpoint. The request reaches the transaction pipeline, but the partner times out before receiving a response. Its retry policy sends the same payment several more times. Each request includes the same `Idempotency-Key`, because they all represent one logical customer payment.

The first request inserts a row into H2's `payment_attempts` table. The unique constraint on `idempotency_key` is the final concurrency guard. The pipeline records the request as `RECEIVED`, evaluates risk, asks the Capstone 4 routing engine to select a supported provider, and then processes the provider and payment instrument. Each lifecycle transition and its matching event are committed together. The terminal state and outcome reason remain linked to the original key.

The retries cannot create additional rows. A duplicate request loads the existing `PaymentAttempt` and returns a `PipelineResult` with `duplicate=true`. It does not evaluate risk again, choose another provider, or invoke the payment instrument a second time. If a partner accidentally reuses the key with a different amount, bank, order or payment method, PayNest rejects the request as an idempotency conflict instead of silently changing the original payment.

Finance can run the report from persisted rows after an application restart. It distinguishes total attempted value from successful volume: only rows marked `SUCCEEDED` contribute to successful volume. `FAILED` attempts contribute to attempted value and the failure count, never to successful volume. `HELD` attempts remain separately visible.

If operations find a row still in `PROCESSING` after a crash, they inspect its event history and reconcile the provider outcome before authorising a new attempt. H2 and an external payment processor do not share a distributed transaction, so the service does not pretend that a local database commit can prove an external payment outcome. The same idempotency key must be reused for retries, and uncertain external outcomes must be reconciled before a new key is issued.
