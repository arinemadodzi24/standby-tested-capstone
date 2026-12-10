package com.paynest.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-side reporting service. Its source of truth is the persistent store. */
public final class PaymentAttemptReportingService {
    private final PaymentAttemptStore store;

    public PaymentAttemptReportingService(PaymentAttemptStore store) {
        this.store = store;
    }

    /** All-time report over persisted rows. */
    public PaymentAttemptReport generate() {
        return aggregate(store.findAll());
    }

    /**
     * End-of-day report using the attempt creation time and an explicit business time zone.
     * The interval is inclusive at day start and exclusive at the next day start.
     */
    public PaymentAttemptReport generateForDay(LocalDate day, ZoneId businessZone) {
        java.time.Instant start = day.atStartOfDay(businessZone).toInstant();
        java.time.Instant end = day.plusDays(1).atStartOfDay(businessZone).toInstant();
        List<PaymentAttempt> dailyAttempts = store.findAll().stream()
                .filter(attempt -> !attempt.createdAt().isBefore(start) && attempt.createdAt().isBefore(end))
                .toList();
        return aggregate(dailyAttempts);
    }

    public String render() {
        return renderReport("ALL TIME", generate());
    }

    public String renderForDay(LocalDate day, ZoneId businessZone) {
        return renderReport(day + " " + businessZone, generateForDay(day, businessZone));
    }

    private PaymentAttemptReport aggregate(List<PaymentAttempt> attempts) {
        Map<AttemptStatus, Long> statuses = new EnumMap<>(AttemptStatus.class);
        Map<String, Long> providers = new HashMap<>();
        BigDecimal attemptedValue = BigDecimal.ZERO;
        BigDecimal successfulVolume = BigDecimal.ZERO;
        long failedAttempts = 0;

        for (PaymentAttempt attempt : attempts) {
            statuses.merge(attempt.status(), 1L, Long::sum);
            if (attempt.providerName() != null) {
                providers.merge(attempt.providerName(), 1L, Long::sum);
            }

            // Attempted value is operational throughput, not revenue.
            attemptedValue = attemptedValue.add(attempt.amount());

            // Finance must never count FAILED/HELD/PROCESSING rows as successful volume.
            if (attempt.status() == AttemptStatus.SUCCEEDED) {
                successfulVolume = successfulVolume.add(attempt.amount());
            }
            if (attempt.status() == AttemptStatus.FAILED) {
                failedAttempts++;
            }
        }

        return new PaymentAttemptReport(attempts.size(), attemptedValue,
                successfulVolume, failedAttempts, statuses, providers);
    }

    private String renderReport(String period, PaymentAttemptReport report) {
        return "PAYMENT ATTEMPT REPORT | period=" + period
                + " | attempts=" + report.totalAttempts()
                + " | attemptedValue=" + report.totalAttemptedValue().toPlainString()
                + " | successfulVolume=" + report.successfulVolume().toPlainString()
                + " | failed=" + report.failedAttempts()
                + " | statuses=" + report.countsByStatus()
                + " | providers=" + report.countsByProvider();
    }
}
