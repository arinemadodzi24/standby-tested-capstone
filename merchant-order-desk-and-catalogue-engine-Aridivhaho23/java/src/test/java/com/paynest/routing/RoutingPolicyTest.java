package com.paynest.routing;

import com.paynest.config.RoutingConfig;
import com.paynest.domain.Transaction;
import com.paynest.providers.*;
import com.paynest.rules.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RoutingPolicyTest {
    private RoutingConfig config; private ProviderA providerA; private ProviderB providerB; private DefaultRoutingEngine engine;
    @BeforeEach void setUp(){
        config=RoutingConfig.demoDefaults(); providerA=new ProviderA(); providerB=new ProviderB();
        engine=new DefaultRoutingEngine(List.of(
                new BankSupportRule(10,"ProviderA",config),new BankSupportRule(10,"ProviderB",config),
                new AmountRoutingRule(20,"ProviderA",config),new AmountRoutingRule(20,"ProviderB",config),
                new FallbackRule(100,config)),List.of(providerA,providerB),config);
    }
    private Transaction tx(String amount,String bank){return new Transaction(new BigDecimal(amount),bank,Instant.parse("2026-11-27T10:00:00Z"));}
    @Test void lowAmountUsesProviderA(){
        RouteDecision d=engine.route(tx("250.00","ABSA"));
        assertSame(providerA,d.getSelectedProvider()); assertFalse(d.isFallbackUsed());
        assertTrue(d.getAppliedRules().stream().anyMatch(s->s.startsWith("AMOUNT_PROVIDERA=MATCH")));
    }
    @Test void highAmountUsesProviderB(){
        assertSame(providerB,engine.route(tx("2500.00","FNB")).getSelectedProvider());
    }
    @Test void exactAmountBoundariesAreDeterministic(){
        assertSame(providerA,engine.route(tx("1000.00","ABSA")).getSelectedProvider());
        assertSame(providerB,engine.route(tx("1000.01","ABSA")).getSelectedProvider());
    }
    @Test void unsupportedBankNeverUsesFallback(){
        RouteDecision d=engine.route(tx("250.00","CAPITEC"));
        assertNull(d.getSelectedProvider()); assertFalse(d.isFallbackUsed());
        assertTrue(d.getReason().contains("CAPITEC"));
    }
    @Test void supportedBankWithNoPrimaryAmountMatchUsesFallback(){
        RouteDecision d=engine.route(tx("2500.00","NEDBANK"));
        assertSame(providerA,d.getSelectedProvider()); assertTrue(d.isFallbackUsed());
        assertTrue(d.getReason().contains("Fallback engaged"));
    }
    @Test void unavailablePrimaryFallsBackWhenFallbackProviderAvailable(){
        providerB.setAvailable(false);
        // Standard Bank's high-value primary is Provider B, so fallback Provider A is selected.
        RouteDecision d=engine.route(tx("2500.00","STANDARD_BANK"));
        assertSame(providerA,d.getSelectedProvider()); assertTrue(d.isFallbackUsed());
    }
    @Test void providerDeclineIsTypedAndObservable(){
        providerA.setDeclineTransactions(true);
        assertThrows(ProviderDeclinedException.class,()->providerA.process(tx("100.00","ABSA")));
    }
    @Test void engineRejectsConfiguredProviderWithAmountRuleButNoBankSupportRule() {
        List<RoutingRule> incompleteRules = List.of(
                // ProviderA has an amount rule but deliberately has no bank-support rule.
                new AmountRoutingRule(20, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config),
                new AmountRoutingRule(20, "ProviderB", config),
                new FallbackRule(100, config));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(incompleteRules, List.of(providerA, providerB), config));

        assertTrue(error.getMessage().contains("PROVIDERA"));
        // An incomplete rule set cannot be constructed, so it cannot route an unsupported bank.
    }
}
