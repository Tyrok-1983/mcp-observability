package dev.example.mcpobs.payment.demo;

import dev.example.mcpobs.payment.grpc.IdempotencyContext;
import dev.example.mcpobs.payment.grpc.IdempotencyInterceptor;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import org.apache.commons.lang3.StringUtils;

/**
 * Серверный интерсептор стаба: читает x-idempotency-key из headers и кладёт в gRPC Context.
 * Нужен потому, что контекст клиента на потоке хендлера недоступен — ключ обязан
 * приходить через Metadata, как и в реальном payment-grpc (проект 9).
 * Без ключа вызов проходит без контекста: createPayment сам вернёт IDEMPOTENCY_KEY_REQUIRED.
 */
public final class ServerIdempotencyInterceptor implements ServerInterceptor {

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        String key = headers.get(IdempotencyInterceptor.HEADER);
        if (StringUtils.isBlank(key)) {
            return next.startCall(call, headers);
        }
        Context ctx = Context.current().withValue(IdempotencyContext.KEY, key);
        return Contexts.interceptCall(ctx, call, headers, next);
    }
}
