package com.paynest.rules;
import com.paynest.config.RoutingConfig;
import com.paynest.domain.Transaction;
import java.util.Objects;
public final class BankSupportRule extends AbstractRoutingRule {
    private final RoutingConfig config;
    public BankSupportRule(int priority, String providerName, RoutingConfig config) {
        super(priority, providerName, "BANK_" + providerName.toUpperCase()); this.config=Objects.requireNonNull(config);
    }
    @Override public boolean matches(Transaction tx){return config.isBankSupported(providerName(), tx.getBank());}
    @Override public RuleKind kind(){return RuleKind.BANK_SUPPORT;}
}
