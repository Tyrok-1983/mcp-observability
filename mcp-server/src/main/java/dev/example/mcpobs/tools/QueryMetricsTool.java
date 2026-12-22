package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.PrometheusSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 2: query_metrics — Prometheus. Имена метрик — только из разрешённого списка. */
@Component
@RequiredArgsConstructor
public class QueryMetricsTool {

    private final ToolRunner runner;
    private final PrometheusSource source;

    @Tool(description = """
            Читает метрики из Prometheus.

            РАЗРЕШЁННЫЕ МЕТРИКИ (только эти имена, запрос иного имени вернёт METRIC_NOT_ALLOWED):
            - payments_created_total — счётчик созданных платежей
            - payment_latency_seconds — гистограмма задержки CreatePayment
            - payment_errors_total — счётчик ошибок платежей

            Режим instant: текущее значение. Режим range: значения за последние sinceMinutes минут (1..1440).
            """)
    public ToolResult queryMetrics(
            @ToolParam(description = "Имя метрики из разрешённого списка") String metricName,
            @ToolParam(description = "Режим: instant или range", required = false) String mode,
            @ToolParam(description = "Для range: сколько минут назад (1..1440)", required = false) Long sinceMinutes) {
        boolean isRange = StringUtils.equalsIgnoreCase(mode, "range");
        return runner.run("query_metrics", metricName,
                () -> isRange
                        ? source.rangeQuery(metricName, ObjectUtils.defaultIfNull(sinceMinutes, 15L))
                        : source.instantQuery(metricName));
    }
}
