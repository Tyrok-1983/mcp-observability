package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** gRPC payment.v1: CreatePayment/GetPayment поверх payment-grpc проекта 9. */
public interface PaymentSource {
    ToolResult createPayment(String orderId, String userId, long amountMinor,
                             String currency, String idempotencyKey);
    ToolResult getPayment(String paymentId);
}
