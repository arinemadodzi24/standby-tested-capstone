package com.paynest.persistence;

/**
 * Result returned by the reliable pipeline.
 * duplicate is true when this call replayed an existing idempotency-key record.
 */
public record PipelineResult(boolean successful, boolean duplicate, PaymentAttempt attempt) { }
