package dev.example.mcpobs.payment.grpc;

import io.grpc.Context;

/** Ключ идемпотентности в gRPC Context (интерполяция demo/real без изменений клиентского кода). */
public final class IdempotencyContext {

    public static final Context.Key<String> KEY = Context.key("idempotency-key");

    private IdempotencyContext() {}

    public static String current() {
        return KEY.get();
    }
}
