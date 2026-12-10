package com.paynest.providers;
public final class ProviderUnavailableException extends ProviderException {
    private static final long serialVersionUID=1L;
    public ProviderUnavailableException(String provider){super(provider + " is unavailable");}
}
