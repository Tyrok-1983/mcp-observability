package dev.example.mcpobs.source.real;

import dev.example.mcpobs.config.SqlGuardPolicy;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SourcesTrino;
import dev.example.mcpobs.core.SqlGuard;
import dev.example.mcpobs.core.SqlGuardCheck;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.TrinoSource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trino JDBC под ролью analyst (read-only): SELECT выполняется только если
 * таблицы — из allowlist (catalog.orders.daily_revenue, catalog.orders.top_users).
 */
@Component
@Profile("real")
public class JdbcTrinoSource implements TrinoSource {

    private final SourcesTrino cfg;
    private final SqlGuardPolicy trinoSqlGuardPolicy;

    public JdbcTrinoSource(SourcesProperties props, SqlGuardPolicy trinoSqlGuardPolicy) {
        this.cfg = props.trino();
        this.trinoSqlGuardPolicy = trinoSqlGuardPolicy;
    }

    @Override
    public ToolResult query(String sql) {
        SqlGuardCheck check = SqlGuard.check(sql, trinoSqlGuardPolicy.maxRows(),
                trinoSqlGuardPolicy.allowedTables());
        if (!check.allowed()) {
            return ToolResult.error("SQL_REJECTED", check.reason());
        }
        if (!StringUtils.containsIgnoreCase(check.normalized(), cfg.catalogPrefix())) {
            return ToolResult.error("CATALOG_REQUIRED",
                    "Запрос должен ссылаться на таблицы с префиксом " + cfg.catalogPrefix() + "...");
        }
        try (Connection conn = DriverManager.getConnection(
                SourcesProperties.require(cfg.url(), "sources.trino.url"),
                SourcesProperties.require(cfg.user(), "sources.trino.user"), null);
             Statement st = conn.createStatement()) {
            st.setQueryTimeout((int) cfg.queryTimeout().toSeconds());
            try (ResultSet rs = st.executeQuery(check.normalized())) {
                List<Map<String, Object>> rows = new ArrayList<>();
                ResultSetMetaData md = rs.getMetaData();
                while (rs.next() && rows.size() < trinoSqlGuardPolicy.maxRows()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= md.getColumnCount(); i++) {
                        row.put(md.getColumnName(i), rs.getObject(i));
                    }
                    rows.add(row);
                }
                return ToolResult.ok(JsonUtils.arrayOfRows(rows));
            }
        } catch (Exception e) {
            return ToolResult.error("TRINO_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }
}
