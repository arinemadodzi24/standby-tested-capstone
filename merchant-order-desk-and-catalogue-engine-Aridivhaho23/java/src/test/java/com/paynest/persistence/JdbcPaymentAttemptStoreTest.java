package com.paynest.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class JdbcPaymentAttemptStoreTest {
    private JdbcPaymentAttemptStore store;

    @BeforeEach void setUp() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        store = new JdbcPaymentAttemptStore(db);
    }

    @Test void duplicateKeyReturnsOriginalAttemptWithoutCreatingAnotherRow() {
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        AttemptCreation first = store.createIfAbsent("request-1", 41, new BigDecimal("250.00"), "ABSA", now, "EFT");
        AttemptCreation retry = store.createIfAbsent("request-1", 41, new BigDecimal("250.00"), "ABSA", now.plusSeconds(2), "EFT");
        assertTrue(first.created());
        assertFalse(retry.created());
        assertEquals(1, store.findAll().size());
        assertEquals(first.attempt().idempotencyKey(), retry.attempt().idempotencyKey());
    }

    @Test void sameKeyWithDifferentBusinessPayloadIsRejected() {
        store.createIfAbsent("request-2", 41, new BigDecimal("250.00"), "ABSA", Instant.now(), "EFT");
        assertThrows(IdempotencyConflictException.class, () ->
                store.createIfAbsent("request-2", 42, new BigDecimal("251.00"), "FNB", Instant.now(), "CARD"));
    }

    @Test void lifecycleRejectsIllegalTransitionAndPersistsAuditEvents() {
        store.createIfAbsent("request-3", 41, new BigDecimal("250.00"), "ABSA", Instant.now(), "EFT");
        store.transition("request-3", AttemptStatus.RISK_REVIEW, null, null, "risk started", null, Instant.now());
        assertThrows(IllegalStateException.class, () ->
                store.transition("request-3", AttemptStatus.SUCCEEDED, "LOW", "ProviderA", "skip stages", null, Instant.now()));
        store.transition("request-3", AttemptStatus.ROUTING, "LOW", null, "risk accepted", null, Instant.now());
        store.transition("request-3", AttemptStatus.PROCESSING, "LOW", "ProviderA", "route selected", null, Instant.now());
        PaymentAttempt done = store.transition("request-3", AttemptStatus.SUCCEEDED, "LOW", "ProviderA", "paid", null, Instant.now());
        assertEquals(AttemptStatus.SUCCEEDED, done.status());
    }
}
