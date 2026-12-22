package dev.example.mcpobs.payment.demo;

import dev.example.mcpobs.payment.grpc.IdempotencyContext;
import dev.example.mcpobs.payment.grpc.IdempotencyInterceptor;
import dev.example.mcpobs.payment.grpc.PaymentErrorMapper;
import dev.example.payment.v1.CancelPaymentsRequest;
import dev.example.payment.v1.CancelPaymentsResponse;
import dev.example.payment.v1.CreatePaymentRequest;
import dev.example.payment.v1.CreatePaymentResponse;
import dev.example.payment.v1.ErrorInfo;
import dev.example.payment.v1.GetPaymentRequest;
import dev.example.payment.v1.Payment;
import dev.example.payment.v1.PaymentServiceGrpc;
import dev.example.payment.v1.PaymentStatus;
import dev.example.payment.v1.StreamPaymentsRequest;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.apache.commons.lang3.StringUtils;

import java.io.Closeable;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * In-process gRPC stub с durable inbox. Демо-семантика совпадает с проектом 9:
 *  - CreatePayment без x-idempotency-key → INVALID_ARGUMENT + ErrorInfo(IDEMPOTENCY_KEY_REQUIRED) в trailers;
 *  - ретрай с тем же ключом → сохранённый результат из inbox (без дубля);
 *  - новый платёж — PENDING, воркер через workerDelayMs переводит в COMPLETED.
 * Единственное хранилище состояния — InboxStore: getPayment/streamPayments/cancelPayments
 * читают из него же, поэтому состояние переживает перезапуск процесса (PostgresInboxStore).
 */
public class PaymentStubServer extends PaymentServiceGrpc.PaymentServiceImplBase implements Closeable {

    public static final String NAME = "payment-stub";

    /** Демо-дефолты: валюты, задержка воркера и лимит стрима — для тестов и ручного запуска. */
    private static final Set<String> DEFAULT_CURRENCIES = Set.of("RUB", "USD", "EUR");
    private static final long DEFAULT_WORKER_DELAY_MS = 300;
    private static final int DEFAULT_STREAM_LIMIT = 10;

    private final InboxStore inbox;
    private final Set<String> allowedCurrencies;
    private final long workerDelayMs;
    private final int streamLimit;
    private final io.grpc.Server server;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();

    /** Удобный конструктор с демо-дефолтами — для тестов; прод-путь идёт через AppConfig. */
    public PaymentStubServer(InboxStore inbox) {
        this(inbox, DEFAULT_CURRENCIES, DEFAULT_WORKER_DELAY_MS, DEFAULT_STREAM_LIMIT);
    }

    public PaymentStubServer(InboxStore inbox, Set<String> allowedCurrencies,
                             long workerDelayMs, int streamLimit) {
        this.inbox = inbox;
        this.allowedCurrencies = allowedCurrencies;
        this.workerDelayMs = workerDelayMs;
        this.streamLimit = streamLimit;
        this.server = InProcessServerBuilder.forName(NAME)
                .addService(this)
                .intercept(new ServerIdempotencyInterceptor())
                .directExecutor()
                .build();
    }

    public void start() throws java.io.IOException {
        server.start();
    }

    @Override
    public void createPayment(CreatePaymentRequest request, StreamObserver<CreatePaymentResponse> responseObserver) {
        String key = IdempotencyContext.current();
        if (StringUtils.isBlank(key)) {
            throwIdempotencyError(responseObserver);
            return;
        }

        // Идемпотентный ретрай: рекорд inbox несёт paymentId и статус сохранённого платежа
        InboxRecord existing = inbox.find(key);
        if (existing != null) {
            respond(responseObserver, existing.paymentId(), PaymentStatus.valueOf(existing.status()));
            return;
        }

        if (!allowedCurrencies.contains(request.getCurrency())) {
            throwOnError(responseObserver, "CURRENCY_NOT_SUPPORTED");
            return;
        }

        String paymentId = "p-" + UUID.randomUUID();
        inbox.save(key, request.getOrderId(), request.getUserId(), request.getAmountMinor(),
                request.getCurrency(), "PENDING", paymentId);

        // Воркер: PENDING → COMPLETED (durable inbox-эмуляция)
        worker.schedule(() -> inbox.complete(key, paymentId, "COMPLETED"),
                workerDelayMs, TimeUnit.MILLISECONDS);

        respond(responseObserver, paymentId, PaymentStatus.PENDING);
    }

    @Override
    public void getPayment(GetPaymentRequest request, StreamObserver<Payment> responseObserver) {
        InboxRecord record = inbox.findByPaymentId(request.getPaymentId());
        if (record == null) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Платёж не найден: " + request.getPaymentId()).asRuntimeException());
            return;
        }
        responseObserver.onNext(toProto(record));
        responseObserver.onCompleted();
    }

    @Override
    public void streamPayments(StreamPaymentsRequest request, StreamObserver<Payment> responseObserver) {
        int limit = request.getLimit() > 0 ? request.getLimit() : streamLimit;
        inbox.listByUser(request.getUserId(), limit).stream()
                .map(PaymentStubServer::toProto)
                .forEach(responseObserver::onNext);
        responseObserver.onCompleted();
    }

    @Override
    public void cancelPayments(CancelPaymentsRequest request, StreamObserver<CancelPaymentsResponse> responseObserver) {
        int cancelled = 0;
        for (String id : request.getPaymentIdsList()) {
            InboxRecord record = inbox.findByPaymentId(id);
            if (record != null && "PENDING".equals(record.status())) {
                inbox.completeByPaymentId(id, "CANCELLED");
                cancelled++;
            }
        }
        responseObserver.onNext(CancelPaymentsResponse.newBuilder().setCancelled(cancelled).build());
        responseObserver.onCompleted();
    }

    private static Payment toProto(InboxRecord record) {
        return Payment.newBuilder()
                .setPaymentId(record.paymentId())
                .setOrderId(record.orderId())
                .setUserId(record.userId())
                .setAmountMinor(record.amountMinor())
                .setCurrency(record.currency())
                .setStatus(PaymentStatus.valueOf(record.status()))
                .build();
    }

    private void throwIdempotencyError(StreamObserver<CreatePaymentResponse> responseObserver) {
        Metadata trailers = new Metadata();
        byte[] raw = ErrorInfo.newBuilder()
                .setReason("IDEMPOTENCY_KEY_REQUIRED")
                .setMessage("Заголовок x-idempotency-key обязателен для CreatePayment")
                .build().toByteArray();
        trailers.put(PaymentErrorMapper.ERROR_INFO, raw);
        responseObserver.onError(Status.INVALID_ARGUMENT
                .withDescription("x-idempotency-key обязателен")
                .asRuntimeException(trailers));
    }

    private void respond(StreamObserver<CreatePaymentResponse> obs, String paymentId, PaymentStatus status) {
        obs.onNext(CreatePaymentResponse.newBuilder().setPaymentId(paymentId).setStatus(status).build());
        obs.onCompleted();
    }

    private void throwOnError(StreamObserver<?> obs, String reason) {
        Metadata trailers = new Metadata();
        byte[] raw = ErrorInfo.newBuilder()
                .setReason(reason).setMessage("reason: " + reason).build().toByteArray();
        trailers.put(PaymentErrorMapper.ERROR_INFO, raw);
        obs.onError(Status.FAILED_PRECONDITION.withDescription(reason).asRuntimeException(trailers));
    }

    @Override
    public void close() {
        worker.shutdownNow();
        server.shutdown();
    }
}
