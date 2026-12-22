package dev.example.mcpobs.source.demo;

import dev.example.mcpobs.config.SqlGuardPolicy;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SqlGuard;
import dev.example.mcpobs.core.SqlGuardCheck;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.TrinoSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Demo-Trino: под ролью analyst доступны только agg-таблицы
 * (catalog.orders.daily_revenue, catalog.orders.top_users) из stub-init.sql.
 */
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DemoTrinoSource implements TrinoSource {

    private final JdbcTemplate jdbc;
    private final SourcesProperties props;
    private final SqlGuardPolicy trinoSqlGuardPolicy;

    @Override
    public ToolResult query(String sql) {
        SqlGuardCheck check = SqlGuard.check(sql, trinoSqlGuardPolicy.maxRows(),
                trinoSqlGuardPolicy.allowedTables());
        if (!check.allowed()) {
            return ToolResult.error("SQL_REJECTED", check.reason());
        }
        String prefix = props.trino().catalogPrefix();
        if (!StringUtils.containsIgnoreCase(check.normalized(), prefix)) {
            return ToolResult.error("CATALOG_REQUIRED",
                    "Запрос должен ссылаться на таблицы с префиксом " + prefix + "...");
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(check.normalized());
            return ToolResult.ok(JsonUtils.arrayOfRows(rows));
        } catch (Exception e) {
            return ToolResult.error("TRINO_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }
}
