package com.paynest.rules;
import com.paynest.config.RoutingConfig;
import com.paynest.domain.Transaction;
import java.util.Objects;
/** Fallback predicate is evaluated only after primary candidates fail and only for known banks. */
public final class FallbackRule extends AbstractRoutingRule {
    private final RoutingConfig config;
    public FallbackRule(int priority, RoutingConfig config) {
        super(priority, Objects.requireNonNull(config).getFallbackProvider(), "FALLBACK_" + config.getFallbackProvider());
        this.config=config;
    }
    @Override public boolean matches(Transaction tx){return config.allSupportedBanks().contains(tx.getBank());}
    @Override public RuleKind kind(){return RuleKind.FALLBACK;}
}
