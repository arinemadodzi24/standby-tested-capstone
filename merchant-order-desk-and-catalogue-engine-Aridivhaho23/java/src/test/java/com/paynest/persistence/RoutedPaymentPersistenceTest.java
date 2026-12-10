package com.paynest.persistence;

import com.paynest.config.RoutingConfig;
import com.paynest.payment.PaymentProcessor;
import com.paynest.payment.RoutedPaymentProcessing;
import com.paynest.payment.rails.EftPayment;
import com.paynest.providers.ProviderA;
import com.paynest.providers.ProviderB;
import com.paynest.risk.BasicRiskEvaluator;
import com.paynest.risk.RiskConfig;
import com.paynest.routing.DecisionLogger;
import com.paynest.routing.DefaultRoutingEngine;
import com.paynest.rules.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RoutedPaymentPersistenceTest {
    @Test void providerOutageIsPersistedAsFailureAndRetryDoesNotReprocess() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        JdbcTransactionHistory history = new JdbcTransactionHistory(db);
        RoutingConfig config = RoutingConfig.demoDefaults();
        ProviderA providerA = new ProviderA(false);
        ProviderB providerB = new ProviderB(true);
        List<RoutingRule> rules = List.of(new BankSupportRule(10, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config), new AmountRoutingRule(20, "ProviderA", config),
                new AmountRoutingRule(20, "ProviderB", config), new FallbackRule(100, config));
        var engine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);
        var risk = new BasicRiskEvaluator(RiskConfig.defaults(), history);
        var processing = new RoutedPaymentProcessing(engine, risk, history,
                new PaymentProcessor(), new DecisionLogger(), store);

        boolean first = processing.processPayment(new EftPayment(), new BigDecimal("100.00"),
                "ABSA", 77, "retryable-key");
        boolean retry = processing.processPayment(new EftPayment(), new BigDecimal("100.00"),
                "ABSA", 77, "retryable-key");

        assertFalse(first);
        assertFalse(retry);
        assertEquals(1, store.findAll().size());
        assertEquals(AttemptStatus.FAILED, store.findByKey("retryable-key").orElseThrow().status());
        PaymentAttemptEvent finalEvent = store.findEventsByKey("retryable-key").getLast();
        assertEquals("retryable-key", finalEvent.idempotencyKey());
        assertEquals(AttemptStatus.FAILED, finalEvent.toStatus());
        assertTrue(finalEvent.detail().contains("unavailable"));
    }

    @Test void successfulDuplicateRequestReusesOriginalResultWithoutChargingAgain() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        JdbcTransactionHistory history = new JdbcTransactionHistory(db);
        RoutingConfig config = RoutingConfig.demoDefaults();
        ProviderA providerA = new ProviderA(true);
        ProviderB providerB = new ProviderB(true);
        List<RoutingRule> rules = List.of(new BankSupportRule(10, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config), new AmountRoutingRule(20, "ProviderA", config),
                new AmountRoutingRule(20, "ProviderB", config), new FallbackRule(100, config));
        var engine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);
        var risk = new BasicRiskEvaluator(RiskConfig.defaults(), history);
        var processing = new RoutedPaymentProcessing(engine, risk, history,
                new PaymentProcessor(), new DecisionLogger(), store);
        java.util.concurrent.atomic.AtomicInteger charges = new java.util.concurrent.atomic.AtomicInteger();
        com.paynest.payment.PaymentMethod instrument = new com.paynest.payment.PaymentMethod() {
            @Override public boolean processPayment(double amount) { charges.incrementAndGet(); return true; }
            @Override public String getPaymentType() { return "TEST_INSTRUMENT"; }
        };

        boolean first = processing.processPayment(instrument, new BigDecimal("100.00"),
                "ABSA", 78, "success-key");
        boolean retry = processing.processPayment(instrument, new BigDecimal("100.00"),
                "ABSA", 78, "success-key");

        assertTrue(first);
        assertTrue(retry);
        assertEquals(1, charges.get(), "the payment instrument must be charged once only");
        assertEquals(1, store.findAll().size());
        assertEquals(AttemptStatus.SUCCEEDED, store.findByKey("success-key").orElseThrow().status());
    }

    @Test void pipelineResultIdentifiesDuplicateReplayAndReturnsSameRecordIdentity() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        JdbcTransactionHistory history = new JdbcTransactionHistory(db);
        RoutingConfig config = RoutingConfig.demoDefaults();
        ProviderA providerA = new ProviderA(true);
        ProviderB providerB = new ProviderB(true);
        List<RoutingRule> rules = List.of(new BankSupportRule(10, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config), new AmountRoutingRule(20, "ProviderA", config),
                new AmountRoutingRule(20, "ProviderB", config), new FallbackRule(100, config));
        var engine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);
        var risk = new BasicRiskEvaluator(RiskConfig.defaults(), history);
        var processing = new RoutedPaymentProcessing(engine, risk, history,
                new PaymentProcessor(), new DecisionLogger(), store);
        var pipeline = new com.paynest.reliability.ReliableTransactionPipeline(processing);

        java.util.concurrent.atomic.AtomicInteger charges = new java.util.concurrent.atomic.AtomicInteger();
        com.paynest.payment.PaymentMethod instrument = new com.paynest.payment.PaymentMethod() {
            @Override public boolean processPayment(double amount) { charges.incrementAndGet(); return true; }
            @Override public String getPaymentType() { return "TEST_PIPELINE_RESULT"; }
        };

        PipelineResult first = pipeline.process(instrument, new BigDecimal("100.00"),
                "ABSA", 79, "pipeline-result-key");
        PipelineResult replay = pipeline.process(instrument, new BigDecimal("100.00"),
                "ABSA", 79, "pipeline-result-key");

        assertTrue(first.successful());
        assertFalse(first.duplicate());
        assertTrue(replay.successful());
        assertTrue(replay.duplicate());
        assertEquals(first.attempt().recordId(), replay.attempt().recordId());
        assertEquals(AttemptStatus.SUCCEEDED,
                store.findEventsByKey("pipeline-result-key").getLast().toStatus());
        assertEquals(1, charges.get());
        assertEquals(1, store.findAll().size());
    }

    @Test void paymentInstrumentExceptionIsPersistedAsTerminalFailure() {
        Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore store = new JdbcPaymentAttemptStore(db);
        JdbcTransactionHistory history = new JdbcTransactionHistory(db);
        RoutingConfig config = RoutingConfig.demoDefaults();
        ProviderA providerA = new ProviderA(true);
        ProviderB providerB = new ProviderB(true);
        List<RoutingRule> rules = List.of(new BankSupportRule(10, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config), new AmountRoutingRule(20, "ProviderA", config),
                new AmountRoutingRule(20, "ProviderB", config), new FallbackRule(100, config));
        var engine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);
        var risk = new BasicRiskEvaluator(RiskConfig.defaults(), history);
        var processing = new RoutedPaymentProcessing(engine, risk, history,
                new PaymentProcessor(), new DecisionLogger(), store);
        com.paynest.payment.PaymentMethod brokenInstrument = new com.paynest.payment.PaymentMethod() {
            @Override public boolean processPayment(double amount) {
                throw new IllegalStateException("simulated instrument failure");
            }
            @Override public String getPaymentType() { return "BROKEN_TEST_INSTRUMENT"; }
        };

        assertThrows(IllegalStateException.class, () -> processing.process(
                brokenInstrument, new BigDecimal("100.00"), "ABSA", 80, "exception-key"));

        PaymentAttempt failed = store.findByKey("exception-key").orElseThrow();
        assertEquals(AttemptStatus.FAILED, failed.status());
        assertTrue(failed.failureReason().contains("simulated instrument failure"));
    }
}
