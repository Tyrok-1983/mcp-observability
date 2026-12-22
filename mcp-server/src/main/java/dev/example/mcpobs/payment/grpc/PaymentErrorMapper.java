package dev.example.mcpobs.payment.grpc;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.example.payment.v1.ErrorInfo;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

/**
 * Разбор ErrorInfo из trailers структурированных ошибок сервера проекта 9:
 * StatusRuntimeException.getTrailers().get(ERROR_INFO).
 * Распознанные reason: IDEMPOTENCY_KEY_REQUIRED, CURRENCY_NOT_SUPPORTED, QUEUE_FULL.
 * Класс ErrorInfo сгенерирован из proto — ручной парсер байтов не нужен.
 */
public final class PaymentErrorMapper {

    public static final Metadata.Key<byte[]> ERROR_INFO =
            Metadata.Key.of("error-info-bin", Metadata.BINARY_BYTE_MARSHALLER);

    private PaymentErrorMapper() {}

    public static Mapped map(StatusRuntimeException e) {
        Status status = e.getStatus();
        Metadata trailers = ObjectUtils.defaultIfNull(e.getTrailers(), new Metadata());

        String reason = null;
        try {
            byte[] raw = trailers.get(ERROR_INFO);
            if (raw != null) {
                reason = ErrorInfo.parseFrom(raw).getReason();
            }
        } catch (InvalidProtocolBufferException ignore) {
            // trailers без корректного error-info: падаем на стандартный статус
        }

        if (StringUtils.isBlank(reason)) {
            return new Mapped(status.getCode().name(), StringUtils.defaultString(status.getDescription()));
        }
        return new Mapped(reason, StringUtils.defaultString(status.getDescription()));
    }

    public record Mapped(String code, String message) {}
}
