package com.paynest.providers;
/** Simulated Provider A. */
public final class ProviderA extends BasePaymentProvider {
    public ProviderA(){super(true);} public ProviderA(boolean available){super(available);}
    @Override public String getName(){return "ProviderA";}
}
