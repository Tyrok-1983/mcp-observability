package dev.example.mcpobs.source.demo;

import dev.example.mcpobs.config.SqlGuardPolicy;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SqlGuard;
import dev.example.mcpobs.core.SqlGuardCheck;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.ClickHouseSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Demo-ClickHouse: PostgreSQL с ReplacingMergeTree-семантикой (stub-init.sql).
 * Агент, забывший FINAL и deleted = 0, получит дубли версий и надгробия —
 * это не ошибка заглушки, а учебная семантика. SQL проходит через SqlGuardPolicy.
 * Токен FINAL (неизвестный Postgres) снимается перед исполнением, его семантика —
 * последняя версия строки без надгробий — эмулируется пост-обработкой выборки:
 * дедупликация по payment_id, а если его нет в выборке — по order_id.
 */
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DemoClickHouseSource implements ClickHouseSource {

    /** Ключ дедупликации: PRIMARY KEY таблицы payments, затем запасной order_id. */
    private static final List<String> KEY_PRIORITY = List.of("payment_id", "order_id");

    private final JdbcTemplate jdbc;
    private final SqlGuardPolicy clickHouseSqlGuardPolicy;

    @Override
    public ToolResult query(String sql) {
        SqlGuardCheck check = SqlGuard.check(sql, clickHouseSqlGuardPolicy.maxRows(),
                clickHouseSqlGuardPolicy.allowedTables());
        if (!check.allowed()) {
            return ToolResult.error("SQL_REJECTED", check.reason());
        }
        String pgSql = stripFinalToken(check.normalized());
        boolean finalSemantics = !pgSql.equals(check.normalized());
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(pgSql);
            if (finalSemantics) {
                rows = applyReplacingMergeTreeFinal(rows);
            }
            return ToolResult.ok(JsonUtils.arrayOfRows(rows));
        } catch (Exception e) {
            return ToolResult.error("CLICKHOUSE_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }

    /** Убирает токен FINAL вне строковых литералов (case-insensitive, на границах слова). */
    static String stripFinalToken(String sql) {
        StringBuilder out = new StringBuilder(sql.length());
        int i = 0;
        boolean inSingle = false;
        boolean inDouble = false;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                out.append(c);
                i++;
                continue;
            }
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                out.append(c);
                i++;
                continue;
            }
            boolean atWordStart = i == 0 || !Character.isJavaIdentifierPart(sql.charAt(i - 1));
            boolean finalTokenHere = i + 5 <= sql.length()
                    && "FINAL".equalsIgnoreCase(sql.substring(i, i + 5))
                    && (i + 5 == sql.length() || !Character.isJavaIdentifierPart(sql.charAt(i + 5)));
            if (!inSingle && !inDouble && atWordStart && finalTokenHere) {
                i += 5; // токен пропускаем, разделители сохраняем
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /** Эмуляция FINAL: по ключу (payment_id, иначе order_id) остаётся одна строка —
     *  с максимальной version, если она в выборке, иначе первая (дубли версий
     *  идентичны по данным). Надгробия (deleted = 1) удаляются, если колонка
     *  deleted присутствует. Ключа нет в выборке (агрегаты) — no-op. */
    private static List<Map<String, Object>> applyReplacingMergeTreeFinal(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        Set<String> columns = rows.get(0).keySet();
        String key = KEY_PRIORITY.stream().filter(columns::contains).findFirst().orElse(null);
        if (key == null) {
            return rows;
        }
        boolean hasVersion = columns.contains("version");
        boolean hasDeleted = columns.contains("deleted");
        Map<Object, Map<String, Object>> latest = new LinkedHashMap<>();
        Map<Object, Long> versions = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Object dedupKey = row.get(key);
            long version = hasVersion ? versionValue(row.get("version")) : Long.MIN_VALUE;
            if (!latest.containsKey(dedupKey) || versions.get(dedupKey) <= version) {
                latest.put(dedupKey, row);
                versions.put(dedupKey, version);
            }
        }
        if (hasDeleted) {
            return latest.values().stream()
                    .filter(row -> !isTombstone(row.get("deleted")))
                    .toList();
        }
        return List.copyOf(latest.values());
    }

    private static long versionValue(Object version) {
        return version instanceof Number n
                ? n.longValue()
                : NumberUtils.toLong(String.valueOf(version), Long.MIN_VALUE);
    }

    private static boolean isTombstone(Object deleted) {
        return deleted instanceof Number n && n.longValue() == 1L;
    }
}
