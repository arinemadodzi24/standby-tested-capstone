package com.paynest.persistence;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PaymentAttemptReportingServiceTest {
    @Test void reportAggregatesPersistedRowsAndProviderAssignments() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        Instant now = Instant.now();
        store.createIfAbsent("report-1", 1, new BigDecimal("100.00"), "ABSA", now, "EFT");
        store.transition("report-1", AttemptStatus.RISK_REVIEW, "LOW", null, "risk ok", null, now);
        store.transition("report-1", AttemptStatus.ROUTING, "LOW", null, "routing", null, now);
        store.transition("report-1", AttemptStatus.PROCESSING, "LOW", "ProviderA", "selected", null, now);
        store.transition("report-1", AttemptStatus.SUCCEEDED, "LOW", "ProviderA", "paid", null, now);
        store.createIfAbsent("report-2", 2, new BigDecimal("250.00"), "FNB", now, "CARD");
        store.transition("report-2", AttemptStatus.RISK_REVIEW, null, null, "risk", null, now);
        store.transition("report-2", AttemptStatus.HELD, "HIGH", null, "high risk", "manual review", now);
        store.createIfAbsent("report-3", 3, new BigDecimal("50.00"), "ABSA", now, "CARD");
        store.transition("report-3", AttemptStatus.RISK_REVIEW, null, null, "risk", null, now);
        store.transition("report-3", AttemptStatus.ROUTING, "LOW", null, "routing", null, now);
        store.transition("report-3", AttemptStatus.FAILED, "LOW", null, "no route", "provider unavailable", now);

        PaymentAttemptReport report = new PaymentAttemptReportingService(store).generate();
        assertEquals(3, report.totalAttempts());
        assertEquals(new BigDecimal("400.00"), report.totalAttemptedValue());
        assertEquals(new BigDecimal("100.00"), report.successfulVolume(),
                "FAILED and HELD amounts must never be reported as successful volume");
        assertEquals(1L, report.failedAttempts());
        assertEquals(1L, report.countsByStatus().get(AttemptStatus.SUCCEEDED));
        assertEquals(1L, report.countsByStatus().get(AttemptStatus.HELD));
        assertEquals(1L, report.countsByStatus().get(AttemptStatus.FAILED));
        assertEquals(1L, report.countsByProvider().get("ProviderA"));
    }
    @Test void dailyReportUsesBusinessZoneAndOnlyPersistedRowsFromThatDay() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        store.createIfAbsent("day-before-midnight", 10, new BigDecimal("75.00"), "ABSA",
                Instant.parse("2026-12-09T20:30:00Z"), "EFT");
        store.createIfAbsent("next-business-day", 11, new BigDecimal("125.00"), "FNB",
                Instant.parse("2026-12-09T22:30:00Z"), "CARD");

        PaymentAttemptReport report = new PaymentAttemptReportingService(store)
                .generateForDay(java.time.LocalDate.of(2026, 12, 9),
                        java.time.ZoneId.of("Africa/Johannesburg"));

        assertEquals(1, report.totalAttempts());
        assertEquals(new BigDecimal("75.00"), report.totalAttemptedValue());
    }
}
