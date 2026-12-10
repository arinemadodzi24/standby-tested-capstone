package com.paynest.rules;
import com.paynest.domain.Transaction;
/** A named, ordered policy predicate. Lower priority numbers run first. */
public interface RoutingRule {
    boolean matches(Transaction transaction);
    int priority();
    String ruleId();
    String providerName();
    RuleKind kind();
    enum RuleKind { BANK_SUPPORT, AMOUNT, FALLBACK }
}
