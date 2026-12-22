package dev.example.mcpobs.payment.grpc;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ForwardingClientCallListener;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import org.springframework.util.StringUtils;

/**
 * Клиентский interceptor: кладёт ключ идемпотентности из gRPC Context
 * в metadata заголовка x-idempotency-key (соглашение с сервером проекта 9).
 */
public class IdempotencyInterceptor implements ClientInterceptor {

    public static final Metadata.Key<String> HEADER =
            Metadata.Key.of("x-idempotency-key", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {

        return new ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, callOptions)) {
            @Override
            public void start(Listener<RespT> responseListener, Metadata headers) {
                String key = IdempotencyContext.current();
                if (StringUtils.hasText(key)) {
                    headers.put(HEADER, key);
                }
                super.start(new ForwardingClientCallListener.SimpleForwardingClientCallListener<>(responseListener) {}, headers);
            }
        };
    }
}
