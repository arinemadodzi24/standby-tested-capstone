package com.paynest.providers;
import com.paynest.domain.Transaction;
import java.util.Objects;
/** Configurable simulation: availability and decline switches make operational failures testable. */
public abstract class BasePaymentProvider implements PaymentProvider {
    private volatile boolean available;
    private volatile boolean declineTransactions;
    protected BasePaymentProvider(){this(true);}
    protected BasePaymentProvider(boolean available){this.available=available;}
    @Override public boolean isAvailable(){return available;}
    public void setAvailable(boolean available){this.available=available;}
    public void setDeclineTransactions(boolean decline){this.declineTransactions=decline;}
    @Override public final boolean process(Transaction transaction){
        Objects.requireNonNull(transaction,"transaction is required");
        if(!available) throw new ProviderUnavailableException(getName());
        if(declineTransactions) throw new ProviderDeclinedException(getName());
        // Honest simulation only: no real bank or payment network is contacted.
        return true;
    }
}
