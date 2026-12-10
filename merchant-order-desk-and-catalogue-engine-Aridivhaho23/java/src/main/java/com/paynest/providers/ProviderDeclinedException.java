package com.paynest.providers;
public final class ProviderDeclinedException extends ProviderException {
    private static final long serialVersionUID=1L;
    public ProviderDeclinedException(String provider){super(provider + " simulated a processor decline");}
}
