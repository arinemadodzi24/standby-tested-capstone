package com.paynest.risk;
import com.paynest.domain.Transaction;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
/** Single-process demo history; deliberately not presented as durable production storage. */
public final class InMemoryTransactionHistory implements TransactionHistory {
    private final List<Transaction> attempts=new CopyOnWriteArrayList<>();
    @Override public long countForBankBetween(String bank, Instant since, Instant through){
        return attempts.stream().filter(t->t.getBank().equalsIgnoreCase(bank)
                && !t.getTimestamp().isBefore(since) && !t.getTimestamp().isAfter(through)).count();
    }
    @Override public void record(Transaction transaction){attempts.add(Objects.requireNonNull(transaction));}
}
