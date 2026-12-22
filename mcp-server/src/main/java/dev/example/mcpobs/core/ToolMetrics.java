package dev.example.mcpobs.core;

import io.micrometer.core.instrument.MeterRegistry;

import java.time.Duration;

/** Метрики тулов: mcp.tool.calls (counter) и mcp.tool.time (timer), тег tool.name. */
public final class ToolMetrics {

    private ToolMetrics() {}

    public static void record(MeterRegistry registry, String toolName, ToolResultStatus status, long elapsedMs) {
        registry.counter("mcp.tool.calls", "tool.name", toolName, "status", status.name()).increment();
        registry.timer("mcp.tool.time", "tool.name", toolName).record(Duration.ofMillis(elapsedMs));
    }
}
