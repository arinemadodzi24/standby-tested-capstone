package com.paynest.providers;
/** Simulated Provider B. */
public final class ProviderB extends BasePaymentProvider {
    public ProviderB(){super(true);} public ProviderB(boolean available){super(available);}
    @Override public String getName(){return "ProviderB";}
}
