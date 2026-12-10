package com.paynest.payment;

import com.paynest.domain.Transaction;
import com.paynest.persistence.*;
import com.paynest.providers.PaymentProvider;
import com.paynest.providers.ProviderException;
import com.paynest.risk.*;
import com.paynest.routing.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Capstone 4 routing adapter and Capstone 5 lifecycle coordinator.
 * The persistent path owns idempotency, risk, routing, provider execution and final outcome writes.
 */
public final class RoutedPaymentProcessing implements IdempotentTransactionAwarePaymentProcessing {
    private final RoutingEngine routingEngine;
    private final RiskEvaluator riskEvaluator;
    private final TransactionHistory history;
    private final PaymentProcessor paymentProcessor;
    private final DecisionLogger logger;
    private final PaymentAttemptStore attemptStore;

    /** Compatibility constructor retained for existing Capstone 4 unit examples. */
    public RoutedPaymentProcessing(RoutingEngine routingEngine, RiskEvaluator riskEvaluator,
                                   TransactionHistory history, PaymentProcessor paymentProcessor,
                                   DecisionLogger logger) {
        this(routingEngine, riskEvaluator, history, paymentProcessor, logger, null);
    }

    public RoutedPaymentProcessing(RoutingEngine routingEngine, RiskEvaluator riskEvaluator,
                                   TransactionHistory history, PaymentProcessor paymentProcessor,
                                   DecisionLogger logger, PaymentAttemptStore attemptStore) {
        this.routingEngine = Objects.requireNonNull(routingEngine);
        this.riskEvaluator = Objects.requireNonNull(riskEvaluator);
        this.history = Objects.requireNonNull(history);
        this.paymentProcessor = Objects.requireNonNull(paymentProcessor);
        this.logger = Objects.requireNonNull(logger);
        this.attemptStore = attemptStore;
    }

    @Override
    public boolean processPayment(PaymentMethod method, double amount, String bankIdentifier) {
        return process(method, BigDecimal.valueOf(amount), bankIdentifier, -1L,
                UUID.randomUUID().toString()).successful();
    }

    @Override
    public boolean processPayment(PaymentMethod method, BigDecimal amount, String bankIdentifier,
                                  long orderId, String idempotencyKey) {
        return process(method, amount, bankIdentifier, orderId, idempotencyKey).successful();
    }

    /**
     * Full pipeline API. A repeated key returns the existing persisted record with duplicate=true
     * and does not repeat routing, provider execution or payment-instrument side effects.
     */
    public PipelineResult process(PaymentMethod method, BigDecimal amount, String bankIdentifier,
                                  long orderId, String idempotencyKey) {
        if (method == null || amount == null || amount.signum() <= 0
                || bankIdentifier == null || bankIdentifier.isBlank()
                || idempotencyKey == null || idempotencyKey.isBlank()) {
            return new PipelineResult(false, false, null);
        }

        Instant now = Instant.now();
        Transaction transaction = new Transaction(amount, bankIdentifier, now);
        if (attemptStore == null) {
            return new PipelineResult(processWithoutPersistence(method, amount, transaction), false, null);
        }

        AttemptCreation creation = attemptStore.createIfAbsent(idempotencyKey, orderId, amount,
                transaction.getBank(), now, method.getPaymentType());
        if (!creation.created()) {
            PaymentAttempt original = creation.attempt();
            logger.logReplay(original);
            return new PipelineResult(original.status() == AttemptStatus.SUCCEEDED, true, original);
        }

        boolean successful = processNewAttempt(method, amount, transaction, idempotencyKey);
        PaymentAttempt finalAttempt = attemptStore.findByKey(idempotencyKey).orElse(creation.attempt());
        return new PipelineResult(successful, false, finalAttempt);
    }

    private boolean processNewAttempt(PaymentMethod method, BigDecimal amount,
                                      Transaction transaction, String idempotencyKey) {
        try {
            attemptStore.transition(idempotencyKey, AttemptStatus.RISK_REVIEW,
                    null, null, "Risk assessment started", null, Instant.now());
            RiskAssessment risk = riskEvaluator.assess(transaction);
            logger.logRisk(risk);
            history.record(transaction);

            if (risk.level() == RiskLevel.HIGH) {
                attemptStore.transition(idempotencyKey, AttemptStatus.HELD, risk.level().name(),
                        null, String.join("; ", risk.reasons()),
                        "High-risk attempt held for manual review", Instant.now());
                return false;
            }

            String riskSummary = risk.reasons().isEmpty()
                    ? "No risk indicators" : String.join("; ", risk.reasons());
            attemptStore.transition(idempotencyKey, AttemptStatus.ROUTING, risk.level().name(),
                    null, "Risk " + risk.level() + ": " + riskSummary + "; routing started",
                    null, Instant.now());
            RouteDecision decision = routingEngine.route(transaction);
            logger.log(decision);
            PaymentProvider provider = decision.getSelectedProvider();
            String routingSummary = "Risk " + risk.level() + ": " + riskSummary
                    + " | Routing: " + decision.getReason();

            if (provider == null) {
                attemptStore.transition(idempotencyKey, AttemptStatus.FAILED, risk.level().name(),
                        null, routingSummary, "No eligible payment provider", Instant.now());
                return false;
            }

            attemptStore.transition(idempotencyKey, AttemptStatus.PROCESSING, risk.level().name(),
                    provider.getName(), routingSummary, null, Instant.now());

            if (!provider.process(transaction)) {
                attemptStore.transition(idempotencyKey, AttemptStatus.FAILED, risk.level().name(),
                        provider.getName(), decision.getReason(),
                        "Provider returned an unsuccessful result", Instant.now());
                return false;
            }

            boolean paid = paymentProcessor.processPayment(method, amount.doubleValue());
            // This terminal transition is also the final audit outcome tied to the idempotency key.
            attemptStore.transition(idempotencyKey,
                    paid ? AttemptStatus.SUCCEEDED : AttemptStatus.FAILED,
                    risk.level().name(), provider.getName(), routingSummary,
                    paid ? null : "Customer payment instrument declined or failed", Instant.now());
            return paid;
        } catch (ProviderException ex) {
            safelyFail(idempotencyKey, ex.getMessage());
            System.out.println("[PROCESSOR_FAILURE] " + ex.getMessage());
            return false;
        } catch (RuntimeException ex) {
            safelyFail(idempotencyKey, "Processing error: " + ex.getMessage());
            throw ex;
        }
    }

    private boolean processWithoutPersistence(PaymentMethod method, BigDecimal amount, Transaction transaction) {
        RiskAssessment risk = riskEvaluator.assess(transaction);
        logger.logRisk(risk);
        history.record(transaction);
        if (risk.level() == RiskLevel.HIGH) return false;

        RouteDecision decision = routingEngine.route(transaction);
        logger.log(decision);
        if (decision.getSelectedProvider() == null) return false;

        try {
            return decision.getSelectedProvider().process(transaction)
                    && paymentProcessor.processPayment(method, amount.doubleValue());
        } catch (ProviderException ex) {
            System.out.println("[PROCESSOR_FAILURE] " + ex.getMessage());
            return false;
        }
    }

    private void safelyFail(String key, String reason) {
        try {
            PaymentAttempt current = attemptStore.findByKey(key).orElse(null);
            if (current != null && !current.status().isTerminal()) {
                attemptStore.transition(key, AttemptStatus.FAILED, null, null, null, reason, Instant.now());
            }
        } catch (RuntimeException persistenceFailure) {
            System.err.println("[PERSISTENCE_FAILURE] Could not record failure for " + key + ": "
                    + persistenceFailure.getMessage());
        }
    }
}
