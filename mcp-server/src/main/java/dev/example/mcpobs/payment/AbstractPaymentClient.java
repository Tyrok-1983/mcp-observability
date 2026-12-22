package dev.example.mcpobs.payment;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.payment.grpc.IdempotencyContext;
import dev.example.mcpobs.payment.grpc.IdempotencyInterceptor;
import dev.example.mcpobs.payment.grpc.PaymentErrorMapper;
import dev.example.mcpobs.source.PaymentSource;
import dev.example.payment.v1.CreatePaymentRequest;
import dev.example.payment.v1.CreatePaymentResponse;
import dev.example.payment.v1.GetPaymentRequest;
import dev.example.payment.v1.Payment;
import dev.example.payment.v1.PaymentServiceGrpc;
import io.grpc.ClientInterceptors;
import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import jakarta.annotation.PreDestroy;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Общая логика payment-клиента: demo и real различаются только построением канала
 * и набором полей в ответе getPayment. Канал закрывается при уничтожении бина (@PreDestroy).
 */
public abstract class AbstractPaymentClient implements PaymentSource {

    private final ManagedChannel channel;
    private final PaymentServiceGrpc.PaymentServiceBlockingStub stub;
    private final Duration deadline;

    protected AbstractPaymentClient(ManagedChannel channel, Duration deadline) {
        this.channel = channel;
        this.deadline = deadline;
        this.stub = PaymentServiceGrpc.newBlockingStub(
                ClientInterceptors.intercept(channel, new IdempotencyInterceptor()));
    }

    @PreDestroy
    void shutdown() {
        channel.shutdown();
    }

    @Override
    public ToolResult createPayment(String orderId, String userId, long amountMinor,
                                    String currency, String idempotencyKey) {
        try {
            CreatePaymentRequest request = CreatePaymentRequest.newBuilder()
                    .setOrderId(orderId).setUserId(userId)
                    .setAmountMinor(amountMinor).setCurrency(currency)
                    .build();

            // attach/detach вместо Context.call: не бросает проверяемых исключений
            Context ctx = Context.current().withValue(IdempotencyContext.KEY, idempotencyKey);
            Context prev = ctx.attach();
            CreatePaymentResponse resp;
            try {
                resp = stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS).createPayment(request);
            } finally {
                ctx.detach(prev);
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("payment_id", resp.getPaymentId());
            data.put("status", resp.getStatus().name());
            data.put("idempotency_key", idempotencyKey);
            return ToolResult.ok(JsonUtils.json(data));
        } catch (StatusRuntimeException e) {
            PaymentErrorMapper.Mapped m = PaymentErrorMapper.map(e);
            return ToolResult.error(m.code(), m.message());
        } catch (Exception e) {
            return ToolResult.error("PAYMENT_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }

    @Override
    public ToolResult getPayment(String paymentId) {
        try {
            Payment p = stub
                    .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .getPayment(GetPaymentRequest.newBuilder().setPaymentId(paymentId).build());
            return ToolResult.ok(JsonUtils.json(paymentData(p)));
        } catch (StatusRuntimeException e) {
            PaymentErrorMapper.Mapped m = PaymentErrorMapper.map(e);
            return ToolResult.error(m.code(), m.message());
        } catch (Exception e) {
            return ToolResult.error("PAYMENT_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }

    /** Набор полей в ответе getPayment: минимальный в demo, расширенный в real. */
    protected Map<String, Object> paymentData(Payment p) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payment_id", p.getPaymentId());
        data.put("status", p.getStatus().name());
        data.put("amount_minor", p.getAmountMinor());
        data.put("currency", p.getCurrency());
        return data;
    }
}
