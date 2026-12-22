package dev.example.mcpobs.api;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Демо-эндпоинт + MCP-инструмент поверх одной логики.
 * Данные — статические заглушки (demo-профиль), БД не трогает.
 */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentToolsController {

    private static final List<Map<String, Object>> PAYMENTS = List.of(
            Map.of("id", "pay-001", "status", "COMPLETED", "amount", 1500.50, "currency", "RUB"),
            Map.of("id", "pay-002", "status", "FAILED", "amount", 99.90, "currency", "RUB"),
            Map.of("id", "pay-003", "status", "PENDING", "amount", 250.00, "currency", "USD"));

    private final AtomicLong requests = new AtomicLong();

    @GetMapping("/{id}")
    public Map<String, Object> getPayment(@PathVariable String id) {
        requests.incrementAndGet();
        return PAYMENTS.stream()
                .filter(p -> id.equals(p.get("id")))
                .findFirst()
                .orElse(Map.of("id", id, "status", "NOT_FOUND"));
    }

    @Tool(name = "getPaymentStatus",
            description = "Возвращает статус платежа по его идентификатору")
    public Map<String, Object> getPaymentStatus(
            @ToolParam(description = "Идентификатор платежа, например pay-001") String id) {
        return getPayment(id);
    }
}
