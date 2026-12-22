package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.PaymentSource;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 7: get_payment — статус платежа по payment_id. */
@Component
@RequiredArgsConstructor
public class GetPaymentTool {

    private final ToolRunner runner;
    private final PaymentSource source;

    @Tool(description = """
            Возвращает статус платежа по payment_id.

            Типичные статусы: PENDING (в обработке), COMPLETED (исполнен),
            FAILED (отклонён), CANCELLED (отменён). Платёж может оставаться в PENDING
            несколько секунд после создания — проверьте позже, а не повторяйте create_payment
            с тем же idempotencyKey.
            """)
    public ToolResult getPayment(
            @ToolParam(description = "ID платежа") String paymentId) {
        return runner.run("get_payment", paymentId, () -> source.getPayment(paymentId));
    }
}
