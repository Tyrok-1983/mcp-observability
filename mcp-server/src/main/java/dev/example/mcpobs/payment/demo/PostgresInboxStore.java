package dev.example.mcpobs.payment.demo;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/** Durable inbox в PostgreSQL (payment_inbox из stub-init.sql): повторный ключ не создаёт дубль. */
@Component
@Profile("demo")
@RequiredArgsConstructor
public class PostgresInboxStore implements InboxStore {

    private static final RowMapper<InboxRecord> MAPPER = (rs, rowNum) -> new InboxRecord(
            rs.getString("order_id"), rs.getString("user_id"), rs.getLong("amount_minor"),
            rs.getString("currency"), rs.getString("status"), rs.getString("payment_id"));

    private static final String SELECT_COLUMNS =
            "SELECT order_id, user_id, amount_minor, currency, status, payment_id FROM payment_inbox";

    private final JdbcTemplate jdbc;

    @Override
    public InboxRecord find(String idempotencyKey) {
        return findWhere("idempotency_key = ?", idempotencyKey);
    }

    @Override
    public InboxRecord findByPaymentId(String paymentId) {
        return findWhere("payment_id = ?", paymentId);
    }

    private InboxRecord findWhere(String condition, String value) {
        List<InboxRecord> rows = jdbc.query(SELECT_COLUMNS + " WHERE " + condition, MAPPER, value);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public List<InboxRecord> listByUser(String userId, int limit) {
        return jdbc.query(SELECT_COLUMNS + " WHERE user_id = ? LIMIT ?", MAPPER, userId, limit);
    }

    @Override
    public void save(String key, String orderId, String userId, long amountMinor,
                     String currency, String status, String paymentId) {
        jdbc.update("""
                INSERT INTO payment_inbox (idempotency_key, order_id, user_id, amount_minor, currency, status, payment_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                """, key, orderId, userId, amountMinor, currency, status, paymentId);
    }

    @Override
    public void complete(String key, String paymentId, String status) {
        jdbc.update("UPDATE payment_inbox SET status = ?, payment_id = ? WHERE idempotency_key = ?",
                status, paymentId, key);
    }

    @Override
    public void completeByPaymentId(String paymentId, String status) {
        jdbc.update("UPDATE payment_inbox SET status = ? WHERE payment_id = ?", status, paymentId);
    }
}
