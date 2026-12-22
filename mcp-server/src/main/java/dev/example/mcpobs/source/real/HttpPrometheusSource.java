package dev.example.mcpobs.source.real;

import dev.example.mcpobs.config.RestClientFactory;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.PrometheusSource;
import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Prometheus HTTP API: /api/v1/query и /api/v1/query_range.
 * Allowlist метрик проверяется тулом query_metrics.
 */
@Component
@Profile("real")
public class HttpPrometheusSource implements PrometheusSource {

    /** Максимум диапазона range-запроса (совпадает с demo-источником, минуты). */
    static final int MAX_RANGE_MINUTES = 1440;

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient http;

    public HttpPrometheusSource(RestClientFactory restClientFactory, SourcesProperties props) {
        this.http = restClientFactory.forUrl(props.prometheus().url(),
                "sources.prometheus.url", props.prometheus().requestTimeout());
    }

    @Override
    public ToolResult instantQuery(String metricName) {
        try {
            Map<String, Object> resp = http.get()
                    .uri(uri -> uri.path("/api/v1/query").queryParam("query", metricName).build())
                    .retrieve().body(MAP_TYPE);
            return ToolResult.ok(JsonUtils.json(Map.of("metric", metricName, "result", resp)));
        } catch (Exception e) {
            return ToolResult.error("PROMETHEUS_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }

    @Override
    public ToolResult rangeQuery(String metricName, long sinceMinutes) {
        if (sinceMinutes <= 0 || sinceMinutes > MAX_RANGE_MINUTES) {
            return ToolResult.error("BAD_RANGE", "sinceMinutes должен быть от 1 до " + MAX_RANGE_MINUTES);
        }
        try {
            long end = System.currentTimeMillis() / 1000;
            long start = end - sinceMinutes * 60;
            Map<String, Object> resp = http.get()
                    .uri(uri -> uri.path("/api/v1/query_range")
                            .queryParam("query", metricName)
                            .queryParam("start", start).queryParam("end", end)
                            .queryParam("step", "15s")
                            .build())
                    .retrieve().body(MAP_TYPE);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("metric", metricName);
            data.put("since_minutes", sinceMinutes);
            data.put("result", resp);
            return ToolResult.ok(JsonUtils.json(data));
        } catch (Exception e) {
            return ToolResult.error("PROMETHEUS_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }
}
