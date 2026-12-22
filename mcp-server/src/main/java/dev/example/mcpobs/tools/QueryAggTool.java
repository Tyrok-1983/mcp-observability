package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.TrinoSource;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 4: query_agg — Trino под ролью analyst, только catalog-префиксированные таблицы. */
@Component
@RequiredArgsConstructor
public class QueryAggTool {

    private final ToolRunner runner;
    private final TrinoSource source;

    @Tool(description = """
            Выполняет read-only SELECT в Trino под ролью analyst (мелкие агрегаты).

            ОБЯЗАТЕЛЬНО: таблицы — только с catalog-префиксом (sources.trino.catalog-prefix),
            например {catalog}.orders.daily_revenue (колонки: day, currency, revenue_minor)
            или {catalog}.orders.top_users (user_id, total_minor, cnt).
            Запрос без префикса вернёт ошибку CATALOG_REQUIRED.
            Только одиночный SELECT, LIMIT добавляется автоматически.
            """)
    public ToolResult queryAgg(
            @ToolParam(description = "SQL-запрос с catalog-префиксом, например "
                    + "SELECT day, revenue_minor FROM catalog.orders.daily_revenue ORDER BY day") String sql) {
        return runner.run("query_agg", sql, () -> source.query(sql));
    }
}
