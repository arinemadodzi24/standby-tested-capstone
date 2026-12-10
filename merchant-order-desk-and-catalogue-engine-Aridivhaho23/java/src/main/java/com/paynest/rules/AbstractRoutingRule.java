package com.paynest.rules;
import java.util.Objects;
public abstract class AbstractRoutingRule implements RoutingRule {
    protected final int priority;
    private final String providerName;
    private final String ruleId;
    protected AbstractRoutingRule(int priority, String providerName, String ruleId) {
        this.priority=priority; this.providerName=Objects.requireNonNull(providerName); this.ruleId=Objects.requireNonNull(ruleId);
    }
    @Override public int priority(){return priority;}
    @Override public String providerName(){return providerName;}
    @Override public String ruleId(){return ruleId;}
}
