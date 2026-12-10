package com.paynest.persistence;

import java.time.Instant;

/** Append-only lifecycle event tied to one idempotent payment attempt. */
public record PaymentAttemptEvent(long eventId, String idempotencyKey, Instant eventTime,
                                  AttemptStatus fromStatus, AttemptStatus toStatus, String detail) { }
