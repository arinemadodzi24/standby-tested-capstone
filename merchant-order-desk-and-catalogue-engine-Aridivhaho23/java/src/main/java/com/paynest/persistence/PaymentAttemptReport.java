package com.paynest.persistence;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Persisted operational aggregates.
 * totalAttemptedValue includes all persisted attempts; successfulVolume includes SUCCEEDED rows only.
 */
public record PaymentAttemptReport(long totalAttempts, BigDecimal totalAttemptedValue,
                                   BigDecimal successfulVolume, long failedAttempts,
                                   Map<AttemptStatus, Long> countsByStatus,
                                   Map<String, Long> countsByProvider) {
    public PaymentAttemptReport {
        countsByStatus = Map.copyOf(countsByStatus);
        countsByProvider = Map.copyOf(countsByProvider);
    }

    /** Backwards-compatible name; this is attempted value, not successful revenue. */
    public BigDecimal totalValue() {
        return totalAttemptedValue;
    }
}
