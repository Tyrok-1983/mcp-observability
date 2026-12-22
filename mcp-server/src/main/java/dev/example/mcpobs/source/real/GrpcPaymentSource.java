package dev.example.mcpobs.source.real;

import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.payment.AbstractPaymentClient;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Real gRPC-клиент к payment-grpc (проект 9): дедлайн и keepalive из properties,
 * x-idempotency-key через IdempotencyInterceptor, структурированные ошибки из ErrorInfo.
 */
@Component
@Profile("real")
public class GrpcPaymentSource extends AbstractPaymentClient {

    public GrpcPaymentSource(SourcesProperties props) {
        super(buildChannel(props), props.payment().deadline());
    }

    private static ManagedChannel buildChannel(SourcesProperties props) {
        String target = SourcesProperties.require(props.payment().target(), "sources.payment.target");
        return ManagedChannelBuilder.forTarget(target)
                .usePlaintext()
                .keepAliveTime(props.payment().keepalive().toMillis(), TimeUnit.MILLISECONDS)
                .build();
    }

    /** Real-ответ: полный набор полей платежа. */
    @Override
    protected Map<String, Object> paymentData(dev.example.payment.v1.Payment p) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payment_id", p.getPaymentId());
        data.put("order_id", p.getOrderId());
        data.put("user_id", p.getUserId());
        data.put("amount_minor", p.getAmountMinor());
        data.put("currency", p.getCurrency());
        data.put("status", p.getStatus().name());
        data.put("created_at", p.getCreatedAt());
        return data;
    }
}
