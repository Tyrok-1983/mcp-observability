package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.ClickHouseSource;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 1: query_orders — SQL к таблице payments (ReplacingMergeTree). */
@Component
@RequiredArgsConstructor
public class QueryOrdersTool {

    private final ToolRunner runner;
    private final ClickHouseSource source;

    @Tool(description = """
            Выполняет read-only SELECT к таблице payments в ClickHouse.

            СЕМАНТИКА ИСТОЧНИКА (обязательно):
            - Таблица payments — ReplacingMergeTree(order_id, version). Без FINAL запрос
              возвращает дубли версий и надгробия (deleted = 1).
            - Всегда добавляйте `FINAL WHERE deleted = 0`: SELECT ... FROM payments FINAL WHERE deleted = 0.
            - Только одиночный SELECT (или WITH ... SELECT). Модификации, вложенные подзапросы
              и системные схемы запрещены, сервер отклонит запрос ошибкой SQL_REJECTED.
            - LIMIT добавляется автоматически (максимум из properties).
            """)
    public ToolResult queryOrders(
            @ToolParam(description = "SQL-запрос: одиночный SELECT к payments, например "
                    + "SELECT payment_id, user_id, amount_minor, currency, status FROM payments FINAL WHERE deleted = 0")
            String sql) {
        return runner.run("query_orders", sql, () -> source.query(sql));
    }
}
