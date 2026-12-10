package com.paynest.routing;

import com.paynest.config.RoutingConfig;
import com.paynest.domain.Transaction;
import com.paynest.providers.PaymentProvider;
import com.paynest.rules.RoutingRule;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Policy router. Lower rule priority numbers execute first. A primary candidate must match BOTH
 * its bank-support and amount rules. Ties are resolved by RoutingConfig.providerPriority().
 */
public final class DefaultRoutingEngine implements RoutingEngine {
    private final List<RoutingRule> rules; private final Map<String,PaymentProvider> providers; private final RoutingConfig config;
    public DefaultRoutingEngine(List<RoutingRule> rules,List<PaymentProvider> providers,RoutingConfig config){
        this.rules=new ArrayList<>(Objects.requireNonNull(rules)); this.config=Objects.requireNonNull(config);
        this.rules.sort(Comparator.comparingInt(RoutingRule::priority).thenComparing(RoutingRule::ruleId));
        Map<String,PaymentProvider> map=new HashMap<>();
        for(PaymentProvider provider:Objects.requireNonNull(providers)){
            String key=normal(provider.getName());
            if(map.putIfAbsent(key,provider)!=null) throw new IllegalArgumentException("Duplicate provider: "+key);
        }
        this.providers=Map.copyOf(map);

        // Fail at startup rather than silently allowing an incomplete provider policy.
        // Every configured provider, including the fallback provider, needs an explicit
        // bank-support rule before this engine can be used.
        Set<String> providersWithBankRules = this.rules.stream()
                .filter(rule -> rule.kind() == RoutingRule.RuleKind.BANK_SUPPORT)
                .map(rule -> normal(rule.providerName()))
                .collect(Collectors.toSet());
        List<String> missingBankRules = config.getProviderNames().stream()
                .filter(name -> !providersWithBankRules.contains(normal(name)))
                .sorted()
                .toList();
        if (!missingBankRules.isEmpty()) {
            throw new IllegalArgumentException(
                    "Missing bank-support rule for configured provider(s): " + String.join(", ", missingBankRules));
        }
    }
    @Override public RouteDecision route(Transaction tx){
        Objects.requireNonNull(tx,"transaction is required");
        List<String> trace=new ArrayList<>();
        Map<String,EnumSet<RoutingRule.RuleKind>> matched=new HashMap<>();
        for(RoutingRule rule:rules){
            if(rule.kind()==RoutingRule.RuleKind.FALLBACK) continue;
            boolean result=rule.matches(tx);
            trace.add(rule.ruleId()+"="+(result?"MATCH":"NO_MATCH"));
            if(result) matched.computeIfAbsent(normal(rule.providerName()),k->EnumSet.noneOf(RoutingRule.RuleKind.class)).add(rule.kind());
        }
        if(!config.allSupportedBanks().contains(tx.getBank()))
            return new RouteDecision(null,"Unsupported bank '"+tx.getBank()+"': no configured provider supports this bank; fallback was not used.",trace,false);

        List<String> unavailable=new ArrayList<>();
        for(String providerName:config.getProviderPriority()){
            EnumSet<RoutingRule.RuleKind> kinds=matched.get(normal(providerName));
            if(kinds==null||!kinds.contains(RoutingRule.RuleKind.BANK_SUPPORT)||!kinds.contains(RoutingRule.RuleKind.AMOUNT)) continue;
            PaymentProvider provider=providers.get(normal(providerName));
            if(provider==null){unavailable.add(providerName+" is not wired");continue;}
            if(!provider.isAvailable()){unavailable.add(providerName+" is unavailable");continue;}
            return new RouteDecision(provider,"Selected "+provider.getName()+" because its bank-support and amount rules matched; provider priority resolved any conflict.",trace,false);
        }

        String fallbackName=config.getFallbackProvider();
        RoutingRule fallback=rules.stream().filter(r->r.kind()==RoutingRule.RuleKind.FALLBACK).findFirst().orElse(null);
        if(fallback!=null){
            boolean fallbackMatches=fallback.matches(tx);
            trace.add(fallback.ruleId()+"="+(fallbackMatches?"MATCH":"NO_MATCH"));
            if(fallbackMatches && fallbackName!=null && config.isBankSupported(fallbackName,tx.getBank())){
                PaymentProvider provider=providers.get(normal(fallbackName));
                if(provider!=null&&provider.isAvailable()){
                    String cause=unavailable.isEmpty()?"no primary provider's amount and bank rules both qualified":"primary route unavailable: "+String.join(", ",unavailable);
                    return new RouteDecision(provider,"Fallback engaged for supported bank '"+tx.getBank()+"' because "+cause+"; selected "+provider.getName()+".",trace,true);
                }
                if(provider==null) unavailable.add(fallbackName+" is not wired");
                else unavailable.add(fallbackName+" fallback is unavailable");
            }
        }
        String why=unavailable.isEmpty()?"No primary provider qualified and no usable fallback was configured":"No usable provider: "+String.join(", ",unavailable);
        return new RouteDecision(null,why+"; bank '"+tx.getBank()+"' is supported, but no processor was selected.",trace,false);
    }
    private static String normal(String value){return value.trim().toUpperCase(Locale.ROOT);}
}
