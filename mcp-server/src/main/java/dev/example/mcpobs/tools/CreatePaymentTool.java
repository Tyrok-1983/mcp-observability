package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.PaymentSource;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 6: create_payment — gRPC CreatePayment с обязательным idempotencyKey (UUID). */
@Component
@RequiredArgsConstructor
public class CreatePaymentTool {

    private final ToolRunner runner;
    private final PaymentSource source;

    @Tool(description = """
            Создаёт платёж через gRPC payment.v1.

            ВАЖНО: параметр idempotencyKey обязателен. Генерируйте UUID на каждый логический
            платёж (java.util.UUID.randomUUID). Повторный вызов с тем же ключом безопасен:
            сервер вернёт сохранённый результат без создания дубля.
            Поддерживаемые валюты: RUB, USD, EUR. Иная валюта → CURRENCY_NOT_SUPPORTED.
            Если ключ не передан, сервер вернёт IDEMPOTENCY_KEY_REQUIRED — это ожидаемая
            структурированная ошибка, а не сбой.
            """)
    public ToolResult createPayment(
            @ToolParam(description = "ID заказа") String orderId,
            @ToolParam(description = "ID пользователя") String userId,
            @ToolParam(description = "Сумма в минорных единицах (например, копейки)") long amountMinor,
            @ToolParam(description = "Валюта: RUB, USD или EUR") String currency,
            @ToolParam(description = "UUID-ключ идемпотентности; сгенерируйте новый для нового платежа")
            String idempotencyKey) {
        return runner.run("create_payment", orderId + "/" + idempotencyKey,
                () -> source.createPayment(orderId, userId, amountMinor, currency, idempotencyKey));
    }
}
