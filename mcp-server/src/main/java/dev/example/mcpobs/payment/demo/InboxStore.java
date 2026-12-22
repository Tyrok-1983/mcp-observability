package dev.example.mcpobs.payment.demo;

import java.util.List;

/** Durable inbox для идемпотентности и единственное хранилище платежей стаба. */
public interface InboxStore {
    /** Возвращает сохранённую запись по ключу идемпотентности или null. */
    InboxRecord find(String idempotencyKey);

    /** Возвращает запись по payment_id (для getPayment и cancelPayments) или null. */
    InboxRecord findByPaymentId(String paymentId);

    /** Список платежей пользователя (для streamPayments), ограниченный limit. */
    List<InboxRecord> listByUser(String userId, int limit);

    /** Сохраняет результат по ключу (INSERT OR IGNORE — повторный ключ не перезаписывает). */
    void save(String idempotencyKey, String orderId, String userId, long amountMinor,
              String currency, String status, String paymentId);

    /** Переводит статус по ключу идемпотентности (воркер стаба). */
    void complete(String idempotencyKey, String paymentId, String status);

    /** Переводит статус по payment_id (cancelPayments: ключ идемпотентности неизвестен). */
    void completeByPaymentId(String paymentId, String status);
}
