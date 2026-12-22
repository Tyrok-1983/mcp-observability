package dev.example.mcpobs.source.demo;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesPrometheus;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.PrometheusSource;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Demo-Prometheus: in-memory метрики с теми же именами, что разрешены в конфиге. */
@Component
@Profile("demo")
public class DemoPrometheusSource implements PrometheusSource {

    /** Максимум диапазона range-запроса (совпадает с ограничением тула, минуты). */
    static final int MAX_RANGE_MINUTES = 1440;

    private final SourcesPrometheus cfg;

    public DemoPrometheusSource(SourcesProperties props) {
        this.cfg = props.prometheus();
    }

    @Override
    public ToolResult instantQuery(String metricName) {
        ToolResult guard = checkName(metricName);
        if (guard != null) {
            return guard;
        }
        double value = ThreadLocalRandom.current().nextDouble(0.1, 9.9);
        return ToolResult.ok(JsonUtils.json(Map.of(
                "metric", metricName,
                "value", List.of(System.currentTimeMillis() / 1000, String.valueOf(value)))));
    }

    @Override
    public ToolResult rangeQuery(String metricName, long sinceMinutes) {
        ToolResult guard = checkName(metricName);
        if (guard != null) {
            return guard;
        }
        if (sinceMinutes <= 0 || sinceMinutes > MAX_RANGE_MINUTES) {
            return ToolResult.error("BAD_RANGE", "sinceMinutes должен быть от 1 до " + MAX_RANGE_MINUTES);
        }
        List<double[]> points = new ArrayList<>();
        long end = System.currentTimeMillis() / 1000;
        for (long t = end - sinceMinutes * 60; t <= end; t += 15) {
            points.add(new double[]{t, ThreadLocalRandom.current().nextDouble(0.1, 9.9)});
        }
        return ToolResult.ok(JsonUtils.json(Map.of("metric", metricName, "points", points.size())));
    }

    private ToolResult checkName(String metricName) {
        List<String> allowed = cfg.metricNames();
        if (CollectionUtils.isEmpty(allowed) || !allowed.contains(metricName)) {
            return ToolResult.error("METRIC_NOT_ALLOWED",
                    "Имя метрики не входит в разрешённый список: " + allowed);
        }
        return null;
    }
}
