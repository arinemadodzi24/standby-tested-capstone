package com.paynest.risk;
import com.paynest.domain.Transaction;
import java.time.Instant;
/** History boundary kept separate so in-memory storage can later be replaced by a durable store. */
public interface TransactionHistory {
    long countForBankBetween(String bank, Instant since, Instant through);
    void record(Transaction transaction);
}
