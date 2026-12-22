package dev.example.mcpobs.payment.demo;

/** Запись durable inbox: сохранённый результат идемпотентного вызова и состояние платежа. */
public record InboxRecord(String orderId, String userId, long amountMinor,
                          String currency, String status, String paymentId) {}
