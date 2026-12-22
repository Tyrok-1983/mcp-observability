package dev.example.mcpobs.core;

import dev.example.mcpobs.audit.AuditBridge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Единая обёртка выполнения тулов: метрики + аудит + нормализация исключений
 * в структурированный ToolResult (агент никогда не получает стек-трейс).
 */
@Component
@RequiredArgsConstructor
public final class ToolRunner {

    private final MeterRegistry registry;
    private final AuditBridge audit;

    public ToolResult run(String toolName, String args, Supplier<ToolResult> body) {
        long start = System.nanoTime();
        ToolResult result;
        try {
            result = body.get();
        } catch (Exception e) {
            result = ToolResult.error("TOOL_INTERNAL", e.getClass().getSimpleName() + ": " + JsonUtils.safeMessage(e));
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        ToolMetrics.record(registry, toolName, result.status(), elapsedMs);
        audit.record(toolName, args, result.status().name(), elapsedMs);
        return result;
    }
}
