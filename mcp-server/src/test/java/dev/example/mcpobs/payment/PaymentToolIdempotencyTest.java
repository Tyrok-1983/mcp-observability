package dev.example.mcpobs.payment;

import dev.example.mcpobs.payment.demo.InMemoryInboxStore;
import dev.example.mcpobs.payment.demo.PaymentStubServer;
import dev.example.mcpobs.payment.grpc.IdempotencyContext;
import dev.example.mcpobs.payment.grpc.IdempotencyInterceptor;
import dev.example.mcpobs.payment.grpc.PaymentErrorMapper;
import dev.example.payment.v1.CreatePaymentRequest;
import dev.example.payment.v1.CreatePaymentResponse;
import dev.example.payment.v1.ErrorInfo;
import dev.example.payment.v1.GetPaymentRequest;
import dev.example.payment.v1.PaymentServiceGrpc;
import dev.example.payment.v1.PaymentStatus;
import io.grpc.ClientInterceptors;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Идемпотентность: без ключа — IDEMPOTENCY_KEY_REQUIRED; ретрай с тем же ключом — без дубля. */
class PaymentToolIdempotencyTest {

    static PaymentStubServer server;
    static PaymentServiceGrpc.PaymentServiceBlockingStub stub;

    @BeforeAll
    static void setUp() throws Exception {
        server = new PaymentStubServer(new InMemoryInboxStore());
        server.start();
        var channel = InProcessChannelBuilder.forName(PaymentStubServer.NAME).directExecutor().build();
        stub = PaymentServiceGrpc.newBlockingStub(
                ClientInterceptors.intercept(channel, new IdempotencyInterceptor()));
    }

    @AfterAll
    static void tearDown() {
        server.close();
    }

    private static CreatePaymentResponse callWith(String key, String orderId) {
        Context ctx = Context.current().withValue(IdempotencyContext.KEY, key);
        Context prev = ctx.attach();
        try {
            return stub.createPayment(CreatePaymentRequest.newBuilder()
                    .setOrderId(orderId).setUserId("u-1").setAmountMinor(150000)
                    .setCurrency("RUB").build());
        } finally {
            ctx.detach(prev);
        }
    }

    /** Вызов без установки ключа: контекст ROOT не содержит IdempotencyContext.KEY. */
    private static void callWithoutKey(String orderId) {
        Context prev = Context.ROOT.attach();
        try {
            stub.createPayment(CreatePaymentRequest.newBuilder()
                    .setOrderId(orderId).setUserId("u-1").setAmountMinor(1)
                    .setCurrency("RUB").build());
        } finally {
            Context.ROOT.detach(prev);
        }
    }

    @Test
    void missingKey_idempotencyKeyRequired() throws Exception {
        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class,
                () -> callWithoutKey("o-1"));
        assertEquals(Status.Code.INVALID_ARGUMENT, ex.getStatus().getCode());
        assertEquals("IDEMPOTENCY_KEY_REQUIRED", extractReason(ex));
    }

    private static String extractReason(StatusRuntimeException e) throws Exception {
        byte[] raw = e.getTrailers().get(PaymentErrorMapper.ERROR_INFO);
        assertNotNull(raw);
        return ErrorInfo.parseFrom(raw).getReason();
    }

    @Test
    void retrySameKey_noDuplicate() {
        String key = UUID.randomUUID().toString();
        CreatePaymentResponse first = callWith(key, "o-10");
        CreatePaymentResponse second = callWith(key, "o-10");
        assertEquals(first.getPaymentId(), second.getPaymentId());
        assertEquals(PaymentStatus.PENDING, second.getStatus());
    }

    @Test
    void newKey_newPayment() {
        String k1 = UUID.randomUUID().toString();
        String k2 = UUID.randomUUID().toString();
        assertNotEquals(callWith(k1, "o-11").getPaymentId(), callWith(k2, "o-11").getPaymentId());
    }

    @Test
    void afterWorkerPaymentCompletes() {
        String key = UUID.randomUUID().toString();
        CreatePaymentResponse resp = callWith(key, "o-12");
        String paymentId = resp.getPaymentId();
        Awaitility.await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            var p = stub.getPayment(GetPaymentRequest.newBuilder().setPaymentId(paymentId).build());
            assertEquals(PaymentStatus.COMPLETED, p.getStatus());
        });
    }
}
