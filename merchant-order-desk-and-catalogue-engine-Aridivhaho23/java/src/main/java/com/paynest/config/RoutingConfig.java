package com.paynest.config;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Central policy configuration. No monetary thresholds or bank allow-lists are hidden in rules. */
public final class RoutingConfig {
    public record ProviderPolicy(Set<String> supportedBanks, BigDecimal minimumAmount, BigDecimal maximumAmount) {
        public ProviderPolicy {
            supportedBanks = normalized(supportedBanks);
            Objects.requireNonNull(minimumAmount, "minimumAmount");
            Objects.requireNonNull(maximumAmount, "maximumAmount");
            if (minimumAmount.signum() < 0 || maximumAmount.compareTo(minimumAmount) < 0)
                throw new IllegalArgumentException("Invalid provider amount range");
        }
        public boolean supportsBank(String bank) { return supportedBanks.contains(normalize(bank)); }
        public boolean supportsAmount(BigDecimal amount) {
            return amount.compareTo(minimumAmount) >= 0 && amount.compareTo(maximumAmount) <= 0;
        }
    }

    private final Map<String, ProviderPolicy> policies;
    private final List<String> providerPriority;
    private final String fallbackProvider;

    public RoutingConfig(Map<String, ProviderPolicy> policies, List<String> providerPriority, String fallbackProvider) {
        if (policies == null || policies.isEmpty()) throw new IllegalArgumentException("At least one provider policy is required");
        Map<String, ProviderPolicy> copy = new LinkedHashMap<>();
        policies.forEach((name, policy) -> copy.put(normalize(name), Objects.requireNonNull(policy)));
        this.policies = Collections.unmodifiableMap(copy);
        this.providerPriority = providerPriority == null ? List.copyOf(copy.keySet()) :
                providerPriority.stream().map(RoutingConfig::normalize).toList();
        if (new HashSet<>(this.providerPriority).size() != this.providerPriority.size())
            throw new IllegalArgumentException("Provider priority contains duplicates");
        if (!copy.keySet().containsAll(this.providerPriority)) throw new IllegalArgumentException("Priority references unknown provider");
        this.fallbackProvider = fallbackProvider == null ? null : normalize(fallbackProvider);
        if (this.fallbackProvider != null && !copy.containsKey(this.fallbackProvider))
            throw new IllegalArgumentException("Fallback provider has no policy");
    }

    public ProviderPolicy policyFor(String provider) { return policies.get(normalize(provider)); }
    public Set<String> allSupportedBanks() {
        Set<String> result = new HashSet<>(); policies.values().forEach(p -> result.addAll(p.supportedBanks())); return Set.copyOf(result);
    }
    public List<String> getProviderPriority() { return providerPriority; }
    public String getFallbackProvider() { return fallbackProvider; }
    public Set<String> getProviderNames() { return policies.keySet(); }
    public boolean isBankSupported(String provider, String bank) {
        ProviderPolicy p = policyFor(provider); return p != null && p.supportsBank(bank);
    }
    public boolean isAmountEligible(String provider, java.math.BigDecimal amount) {
        ProviderPolicy p = policyFor(provider); return p != null && p.supportsAmount(amount);
    }

    /** Demonstration policy: A is economical for smaller amounts; B handles larger amounts. */
    // The fallback provider is A, which is the default for any amount and bank not supported by B in the paynest application.
    public static RoutingConfig demoDefaults() {
        Map<String, ProviderPolicy> policies = new LinkedHashMap<>();
        policies.put("ProviderA", new ProviderPolicy(Set.of("ABSA", "FNB","CAPITEC", "NEDBANK", "STANDARD_BANK"),
                new BigDecimal("0.01"), new BigDecimal("1000.00")));
        policies.put("ProviderB", new ProviderPolicy(Set.of("ABSA", "FNB", "STANDARD_BANK"),
                new BigDecimal("1000.01"), new BigDecimal("100000.00")));
        return new RoutingConfig(policies, List.of("ProviderA", "ProviderB"), "ProviderA");
    }
    private static Set<String> normalized(Set<String> values) {
        if (values == null) return Set.of(); Set<String> result = new HashSet<>();
        values.forEach(v -> result.add(normalize(v))); return Set.copyOf(result);
    }
    private static String normalize(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Provider/bank name is required");
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
