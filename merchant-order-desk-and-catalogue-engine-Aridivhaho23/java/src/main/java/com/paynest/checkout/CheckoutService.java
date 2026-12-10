package com.paynest.checkout;

import java.math.BigDecimal;
import java.util.Objects;

import com.paynest.domain.Order;
import com.paynest.payment.PaymentMethod;
import com.paynest.payment.PaymentProcessing;
import com.paynest.payment.TransactionAwarePaymentProcessing;
import com.paynest.payment.IdempotentTransactionAwarePaymentProcessing;
import java.util.UUID;
import com.paynest.shared.RandFormat;

/** Orchestrates checkout without making the Order entity responsible for payment processing. */
public class CheckoutService {
    private final PaymentProcessing paymentProcessing;

    public CheckoutService(PaymentProcessing paymentProcessing) {
        this.paymentProcessing = Objects.requireNonNull(paymentProcessing,
                "payment processing is required");
    }

    /** Attempts payment for the order's single authoritative grand total. */
    public boolean checkout(Order order, PaymentMethod paymentMethod) {
        return checkoutInternal(order, paymentMethod, null, null);
    }

    /** Capstone 4 entry point: supplies the bank identifier required for risk and processor routing. */
    public boolean checkout(Order order, PaymentMethod paymentMethod, String bankIdentifier) {
        if (bankIdentifier == null || bankIdentifier.isBlank()) {
            throw new IllegalArgumentException("bank identifier is required for routed checkout");
        }
        return checkoutInternal(order, paymentMethod, bankIdentifier, UUID.randomUUID().toString());
    }

    /** Capstone 4 entry point: caller supplies a stable key so retries cannot charge twice. */
    public boolean checkout(Order order, PaymentMethod paymentMethod, String bankIdentifier,
                            String idempotencyKey) {
        if (bankIdentifier == null || bankIdentifier.isBlank())
            throw new IllegalArgumentException("bank identifier is required for routed checkout");
        if (idempotencyKey == null || idempotencyKey.isBlank())
            throw new IllegalArgumentException("idempotency key is required");
        return checkoutInternal(order, paymentMethod, bankIdentifier, idempotencyKey);
    }

    private boolean checkoutInternal(Order order, PaymentMethod paymentMethod, String bankIdentifier,
                                     String idempotencyKey) {
        Objects.requireNonNull(order, "order cannot be null");

        if (order.isPaid())
        {
            System.out.println("Order #" + order.getId() + " is already paid; no payment taken.");
            return false;
        }
        if (paymentMethod == null)
        {
            order.markPaymentFailed();
            System.out.println("Order #" + order.getId() + " was NOT completed: no payment method selected.");
            return false;
        }

        BigDecimal grandTotal = order.calculateTotalInclVat();
        if (grandTotal.signum() <= 0)
        {
            order.markPaymentFailed();
            System.out.println("Order #" + order.getId() + " was NOT completed: order total must be positive.");
            return false;
        }

        double amount = grandTotal.doubleValue();
        boolean success;
        if (bankIdentifier != null && paymentProcessing instanceof IdempotentTransactionAwarePaymentProcessing aware) {
            success = aware.processPayment(paymentMethod, grandTotal, bankIdentifier, order.getId(),
                    idempotencyKey == null ? UUID.randomUUID().toString() : idempotencyKey);
        } else if (bankIdentifier != null && paymentProcessing instanceof TransactionAwarePaymentProcessing aware) {
            success = aware.processPayment(paymentMethod, amount, bankIdentifier);
        } else {
            success = paymentProcessing.processPayment(paymentMethod, amount);
        }
        if (success)
        {
            order.markPaid();
            System.out.println("Order #" + order.getId() + " completed via " + paymentMethod.getPaymentType()
                    + " for " + RandFormat.format(amount));
        } else {
            order.markPaymentFailed();
            System.out.println("Order #" + order.getId() + " was NOT completed: payment unsuccessful.");
        }
        return success;
    }
}
