package com.paynest.providers;
import com.paynest.domain.Transaction;
/** Upstream processor abstraction, separate from the customer's selected PaymentMethod. */
public interface PaymentProvider {
    boolean process(Transaction transaction);
    boolean isAvailable();
    String getName();
}
