package com.paynest.persistence;

import com.paynest.domain.Transaction;
import com.paynest.risk.TransactionHistory;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Durable velocity history used by risk scoring; history survives application restarts. */
public final class JdbcTransactionHistory implements TransactionHistory {
    private final Database database;
    public JdbcTransactionHistory(Database database) { this.database = database; }

    @Override public long countForBankBetween(String bank, Instant since, Instant through) {
        try (var c = database.open(); var ps = c.prepareStatement("""
                SELECT COUNT(*) FROM transaction_velocity_events
                WHERE bank_identifier=? AND occurred_at>=? AND occurred_at<=?
                """)) {
            ps.setString(1, bank);
            ps.setObject(2, OffsetDateTime.ofInstant(since, ZoneOffset.UTC));
            ps.setObject(3, OffsetDateTime.ofInstant(through, ZoneOffset.UTC));
            try (var rs = ps.executeQuery()) { rs.next(); return rs.getLong(1); }
        } catch (SQLException ex) { throw new PersistenceException("Could not read velocity history", ex); }
    }

    @Override public void record(Transaction transaction) {
        try (var c = database.open(); var ps = c.prepareStatement(
                "INSERT INTO transaction_velocity_events(bank_identifier,occurred_at) VALUES(?,?)")) {
            ps.setString(1, transaction.getBank());
            ps.setObject(2, OffsetDateTime.ofInstant(transaction.getTimestamp(), ZoneOffset.UTC));
            ps.executeUpdate();
        } catch (SQLException ex) { throw new PersistenceException("Could not persist velocity event", ex); }
    }
}
