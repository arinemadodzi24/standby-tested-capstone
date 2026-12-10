package com.paynest.payment;

import java.math.BigDecimal;

/** Explicit idempotent entry point used by routed checkout. */
public interface IdempotentTransactionAwarePaymentProcessing extends TransactionAwarePaymentProcessing {
    boolean processPayment(PaymentMethod method, BigDecimal amount, String bankIdentifier,
                           long orderId, String idempotencyKey);
}
