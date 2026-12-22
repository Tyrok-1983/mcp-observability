package dev.example.mcpobs.payment.demo;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory inbox для юнит-тестов идемпотентности. */
public class InMemoryInboxStore implements InboxStore {

    private final Map<String, InboxRecord> inbox = new ConcurrentHashMap<>();

    @Override
    public InboxRecord find(String idempotencyKey) {
        return inbox.get(idempotencyKey);
    }

    @Override
    public InboxRecord findByPaymentId(String paymentId) {
        return inbox.values().stream()
                .filter(r -> r.paymentId().equals(paymentId))
                .findFirst()
                .orElse(null);
    }

    @Override
    public List<InboxRecord> listByUser(String userId, int limit) {
        return inbox.values().stream()
                .filter(r -> r.userId().equals(userId))
                .limit(limit)
                .toList();
    }

    @Override
    public void save(String key, String orderId, String userId, long amountMinor,
                     String currency, String status, String paymentId) {
        inbox.putIfAbsent(key, new InboxRecord(orderId, userId, amountMinor, currency, status, paymentId));
    }

    @Override
    public void complete(String key, String paymentId, String status) {
        inbox.computeIfPresent(key, (k, r) -> new InboxRecord(r.orderId(), r.userId(),
                r.amountMinor(), r.currency(), status, paymentId));
    }

    @Override
    public void completeByPaymentId(String paymentId, String status) {
        inbox.forEach((key, record) -> {
            if (record.paymentId().equals(paymentId)) {
                inbox.computeIfPresent(key, (k, r) -> new InboxRecord(r.orderId(), r.userId(),
                        r.amountMinor(), r.currency(), status, paymentId));
            }
        });
    }
}
