package com.paynest.payment;
/** Optional extension for processors that need the customer's bank context for routing. */
public interface TransactionAwarePaymentProcessing extends PaymentProcessing {
    boolean processPayment(PaymentMethod method,double amount,String bankIdentifier);
    @Override default boolean processPayment(PaymentMethod method,double amount){
        return processPayment(method,amount,"UNKNOWN");
    }
}
