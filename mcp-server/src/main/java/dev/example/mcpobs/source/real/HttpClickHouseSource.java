package dev.example.mcpobs.source.real;

import com.fasterxml.jackson.core.type.TypeReference;
import dev.example.mcpobs.config.RestClientFactory;
import dev.example.mcpobs.config.SqlGuardPolicy;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SqlGuard;
import dev.example.mcpobs.core.SqlGuardCheck;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.ClickHouseSource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ClickHouse через HTTP (endpoint /): query в POST body, JSONEachRow-ответ.
 * Лимит строк — SqlGuardPolicy (rowLimit); SQL проходит через SqlGuard.
 * Ответ — NDJSON: одна строка = один JSON-объект (переводы строк внутри
 * значений экранированы), поэтому парсим построчно.
 */
@Component
@Profile("real")
public class HttpClickHouseSource implements ClickHouseSource {

    private static final TypeReference<Map<String, Object>> ROW_TYPE =
            new TypeReference<>() {};

    private final RestClient http;
    private final SqlGuardPolicy policy;

    public HttpClickHouseSource(RestClientFactory restClientFactory, SourcesProperties props,
                                SqlGuardPolicy clickHouseSqlGuardPolicy) {
        this.policy = clickHouseSqlGuardPolicy;
        this.http = restClientFactory.forUrl(props.clickhouse().url(),
                "sources.clickhouse.url", props.clickhouse().requestTimeout());
    }

    @Override
    public ToolResult query(String sql) {
        SqlGuardCheck check = SqlGuard.check(sql, policy.maxRows(), policy.allowedTables());
        if (!check.allowed()) {
            return ToolResult.error("SQL_REJECTED", check.reason());
        }
        try {
            byte[] body = http.post()
                    .uri(uri -> uri.path("/").queryParam("default_format", "JSONEachRow")
                            .queryParam("max_result_rows", policy.maxRows())
                            .queryParam("result_overflow_mode", "break")
                            .build())
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(check.normalized())
                    .retrieve()
                    .body(byte[].class);

            List<Map<String, Object>> rows = new ArrayList<>();
            for (String line : new String(body, StandardCharsets.UTF_8).split("\n")) {
                if (StringUtils.isNotBlank(line)) {
                    rows.add(JsonUtils.MAPPER.readValue(line, ROW_TYPE));
                }
            }
            return ToolResult.ok(JsonUtils.arrayOfRows(rows));
        } catch (Exception e) {
            return ToolResult.error("CLICKHOUSE_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }
}
