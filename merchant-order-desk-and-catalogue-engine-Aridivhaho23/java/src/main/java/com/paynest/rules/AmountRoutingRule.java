package com.paynest.rules;
import com.paynest.config.RoutingConfig;
import com.paynest.domain.Transaction;
import java.util.Objects;
public final class AmountRoutingRule extends AbstractRoutingRule {
    private final RoutingConfig config;
    public AmountRoutingRule(int priority, String providerName, RoutingConfig config) {
        super(priority, providerName, "AMOUNT_" + providerName.toUpperCase()); this.config=Objects.requireNonNull(config);
    }
    @Override public boolean matches(Transaction tx){return config.isAmountEligible(providerName(), tx.getAmount());}
    @Override public RuleKind kind(){return RuleKind.AMOUNT;}
}
