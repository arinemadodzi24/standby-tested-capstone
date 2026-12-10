package com.paynest.persistence;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** JDBC adapter with a unique-key boundary and atomic status/event writes. */
public final class JdbcPaymentAttemptStore implements PaymentAttemptStore {
    private final Database database;

    public JdbcPaymentAttemptStore(Database database) { this.database = database; }

    @Override
    public AttemptCreation createIfAbsent(String key, long orderId, BigDecimal amount,
                                         String bank, Instant now, String paymentMethod) {
        try (Connection c = database.open()) {
            c.setAutoCommit(false);
            try {
                try (var ps = c.prepareStatement("""
                        INSERT INTO payment_attempts
                        (idempotency_key, order_id, amount, bank_identifier, created_at, updated_at,
                         status, payment_method, version)
                        VALUES (?, ?, ?, ?, ?, ?, 'RECEIVED', ?, 0)
                        """)) {
                    ps.setString(1, key); ps.setLong(2, orderId); ps.setBigDecimal(3, amount);
                    ps.setString(4, bank); ps.setObject(5, OffsetDateTime.ofInstant(now, java.time.ZoneOffset.UTC)); ps.setObject(6, OffsetDateTime.ofInstant(now, java.time.ZoneOffset.UTC));
                    ps.setString(7, paymentMethod); ps.executeUpdate();
                }
                insertEvent(c, key, null, AttemptStatus.RECEIVED, "Request accepted", now);
                c.commit();
                return new AttemptCreation(findByKey(key).orElseThrow(), true);
            } catch (SQLException insertFailure) {
                c.rollback();
                if (isUniqueViolation(insertFailure)) {
                    PaymentAttempt existing = findByKey(key).orElseThrow(() -> insertFailure);
                    if (existing.orderId() != orderId || existing.amount().compareTo(amount) != 0
                            || !existing.bankIdentifier().equals(bank)
                            || !java.util.Objects.equals(existing.paymentMethod(), paymentMethod)) {
                        throw new IdempotencyConflictException(key);
                    }
                    return new AttemptCreation(existing, false);
                }
                throw insertFailure;
            }
        } catch (SQLException ex) {
            throw new PersistenceException("Could not create payment attempt", ex);
        }
    }

    @Override
    public PaymentAttempt transition(String key, AttemptStatus next, String riskLevel,
                                     String provider, String decisionReason, String failureReason, Instant now) {
        try (Connection c = database.open()) {
            c.setAutoCommit(false);
            try {
                PaymentAttempt current = findByKey(c, key).orElseThrow(
                        () -> new IllegalArgumentException("Unknown idempotency key: " + key));
                if (!current.status().canTransitionTo(next)) {
                    throw new IllegalStateException("Illegal payment-attempt transition: "
                            + current.status() + " -> " + next);
                }
                try (var ps = c.prepareStatement("""
                        UPDATE payment_attempts SET status=?, risk_level=COALESCE(?, risk_level),
                          provider_name=COALESCE(?, provider_name),
                          decision_reason=COALESCE(?, decision_reason),
                          failure_reason=?, updated_at=?, version=version+1
                        WHERE idempotency_key=? AND status=?
                        """)) {
                    ps.setString(1, next.name()); ps.setString(2, riskLevel); ps.setString(3, provider);
                    ps.setString(4, decisionReason); ps.setString(5, failureReason);
                    ps.setObject(6, OffsetDateTime.ofInstant(now, java.time.ZoneOffset.UTC)); ps.setString(7, key); ps.setString(8, current.status().name());
                    if (ps.executeUpdate() != 1) throw new IllegalStateException("Concurrent status update detected");
                }
                String detail = decisionReason == null ? failureReason
                        : failureReason == null ? decisionReason
                        : decisionReason + " | outcome: " + failureReason;
                insertEvent(c, key, current.status(), next, detail, now);
                c.commit();
                return findByKey(key).orElseThrow();
            } catch (RuntimeException ex) {
                c.rollback(); throw ex;
            } catch (SQLException ex) {
                c.rollback(); throw ex;
            }
        } catch (SQLException ex) {
            throw new PersistenceException("Could not update payment attempt " + key, ex);
        }
    }

    @Override public Optional<PaymentAttempt> findByKey(String key) {
        try (Connection c = database.open()) { return findByKey(c, key); }
        catch (SQLException ex) { throw new PersistenceException("Could not read payment attempt", ex); }
    }

    @Override public List<PaymentAttempt> findAll() {
        try (Connection c = database.open(); var ps = c.prepareStatement(
                "SELECT * FROM payment_attempts ORDER BY created_at, id"); ResultSet rs = ps.executeQuery()) {
            List<PaymentAttempt> rows = new ArrayList<>();
            while (rs.next()) rows.add(map(rs));
            return List.copyOf(rows);
        } catch (SQLException ex) { throw new PersistenceException("Could not list payment attempts", ex); }
    }

    @Override public List<PaymentAttemptEvent> findEventsByKey(String key) {
        try (Connection c = database.open(); var ps = c.prepareStatement("""
                SELECT event_id, idempotency_key, event_time, from_status, to_status, detail
                FROM payment_attempt_events
                WHERE idempotency_key=?
                ORDER BY event_time, event_id
                """)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                List<PaymentAttemptEvent> events = new ArrayList<>();
                while (rs.next()) {
                    String from = rs.getString("from_status");
                    events.add(new PaymentAttemptEvent(rs.getLong("event_id"),
                            rs.getString("idempotency_key"),
                            rs.getObject("event_time", OffsetDateTime.class).toInstant(),
                            from == null ? null : AttemptStatus.valueOf(from),
                            AttemptStatus.valueOf(rs.getString("to_status")),
                            rs.getString("detail")));
                }
                return List.copyOf(events);
            }
        } catch (SQLException ex) {
            throw new PersistenceException("Could not read payment-attempt events for " + key, ex);
        }
    }

    private Optional<PaymentAttempt> findByKey(Connection c, String key) throws SQLException {
        try (var ps = c.prepareStatement("SELECT * FROM payment_attempts WHERE idempotency_key=?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    private static PaymentAttempt map(ResultSet rs) throws SQLException {
        return new PaymentAttempt(rs.getLong("id"), rs.getString("idempotency_key"), rs.getLong("order_id"),
                rs.getBigDecimal("amount"), rs.getString("bank_identifier"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                AttemptStatus.valueOf(rs.getString("status")), rs.getString("risk_level"),
                rs.getString("provider_name"), rs.getString("payment_method"),
                rs.getString("decision_reason"), rs.getString("failure_reason"));
    }

    private static void insertEvent(Connection c, String key, AttemptStatus from, AttemptStatus to,
                                    String detail, Instant now) throws SQLException {
        try (var ps = c.prepareStatement("""
                INSERT INTO payment_attempt_events(idempotency_key,event_time,from_status,to_status,detail)
                VALUES(?,?,?,?,?)
                """)) {
            ps.setString(1, key); ps.setObject(2, OffsetDateTime.ofInstant(now, java.time.ZoneOffset.UTC)); ps.setString(3, from == null ? null : from.name());
            ps.setString(4, to.name()); ps.setString(5, detail); ps.executeUpdate();
        }
    }

    private static boolean isUniqueViolation(SQLException ex) {
        for (SQLException e = ex; e != null; e = e.getNextException())
            if ("23505".equals(e.getSQLState())) return true;
        return false;
    }

}
