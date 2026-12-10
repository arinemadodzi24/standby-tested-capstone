package com.paynest.reliability;

import com.paynest.domain.Transaction;
import com.paynest.payment.IdempotentTransactionAwarePaymentProcessing;
import com.paynest.payment.PaymentMethod;
import com.paynest.payment.RoutedPaymentProcessing;
import com.paynest.persistence.PipelineResult;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Named Capstone 5 application boundary for reliable transaction processing.
 * The Capstone 4 routed processor remains the reusable implementation of risk/routing/provider stages.
 */
public final class ReliableTransactionPipeline implements IdempotentTransactionAwarePaymentProcessing {
    private final RoutedPaymentProcessing processing;

    public ReliableTransactionPipeline(RoutedPaymentProcessing processing) {
        this.processing = Objects.requireNonNull(processing);
    }

    /** Coordinates the complete persisted lifecycle and exposes whether this was an idempotent replay. */
    public PipelineResult process(PaymentMethod method, BigDecimal amount, String bankIdentifier,
                                  long orderId, String idempotencyKey) {
        return processing.process(method, amount, bankIdentifier, orderId, idempotencyKey);
    }

    @Override
    public boolean processPayment(PaymentMethod method, BigDecimal amount, String bankIdentifier,
                                  long orderId, String idempotencyKey) {
        return process(method, amount, bankIdentifier, orderId, idempotencyKey).successful();
    }

    @Override
    public boolean processPayment(PaymentMethod method, double amount, String bankIdentifier) {
        return processing.processPayment(method, amount, bankIdentifier);
    }
}
