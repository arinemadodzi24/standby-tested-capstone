package com.paynest.persistence;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Durable transaction snapshot and lifecycle read model.
 * recordId is the database identity; idempotencyKey is the caller's stable request identity.
 */
public record PaymentAttempt(long recordId, String idempotencyKey, long orderId, BigDecimal amount,
                             String bankIdentifier, Instant createdAt, Instant updatedAt,
                             AttemptStatus status, String riskLevel, String providerName,
                             String paymentMethod, String decisionReason, String failureReason) { }
