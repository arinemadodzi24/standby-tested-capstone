package com.paynest.routing;
import com.paynest.providers.PaymentProvider;
import java.util.*;
/** Immutable, replayable result of the policy decision. */
public final class RouteDecision {
    private final PaymentProvider selectedProvider; private final String reason;
    private final List<String> appliedRules; private final boolean fallbackUsed;
    public RouteDecision(PaymentProvider selectedProvider,String reason,List<String> appliedRules,boolean fallbackUsed){
        this.selectedProvider=selectedProvider; this.reason=Objects.requireNonNull(reason);
        this.appliedRules=List.copyOf(appliedRules==null?List.of():appliedRules); this.fallbackUsed=fallbackUsed;
    }
    public PaymentProvider getSelectedProvider(){return selectedProvider;}
    public String getReason(){return reason;}
    /** Entries include MATCH/NO_MATCH and retain evaluation order for audit. */
    public List<String> getAppliedRules(){return appliedRules;}
    public boolean isFallbackUsed(){return fallbackUsed;}
}
