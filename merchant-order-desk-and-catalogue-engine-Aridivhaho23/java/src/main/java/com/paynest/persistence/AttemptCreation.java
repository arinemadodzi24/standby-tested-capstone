package com.paynest.persistence;

/** Indicates whether the key created a new attempt or replayed an existing one. */
public record AttemptCreation(PaymentAttempt attempt, boolean created) { }
