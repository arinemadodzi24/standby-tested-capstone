package com.paynest.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Persistence port: services depend on this abstraction, not JDBC or a concrete database. */
public interface PaymentAttemptStore {
    AttemptCreation createIfAbsent(String key, long orderId, BigDecimal amount,
                                   String bank, Instant now, String paymentMethod);
    PaymentAttempt transition(String key, AttemptStatus next, String riskLevel,
                              String provider, String decisionReason, String failureReason, Instant now);
    Optional<PaymentAttempt> findByKey(String key);
    List<PaymentAttempt> findAll();
    List<PaymentAttemptEvent> findEventsByKey(String key);
}
