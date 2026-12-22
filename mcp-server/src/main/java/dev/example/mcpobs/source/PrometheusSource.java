package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** Prometheus: мгновенные значения и диапазоны по заранее разрешённым именам метрик. */
public interface PrometheusSource {
    ToolResult instantQuery(String metricName);
    ToolResult rangeQuery(String metricName, long sinceMinutes);
}
