package com.paynest.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Locale;

/** One bank-scoped payment attempt. Money stays decimal throughout the routing domain. */
public final class Transaction {
    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        this.amount = Objects.requireNonNull(amount, "amount is required");
        if (amount.signum() <= 0) throw new IllegalArgumentException("amount must be positive");
        if (bank == null || bank.isBlank()) throw new IllegalArgumentException("bank is required");
        this.bank = bank.trim().toUpperCase(Locale.ROOT);
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp is required");
    }
    public BigDecimal getAmount() { return amount; }
    public String getBank() { return bank; }
    public Instant getTimestamp() { return timestamp; }
}
