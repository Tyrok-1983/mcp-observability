package dev.example.mcpobs.core;

import org.apache.commons.lang3.math.NumberUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Read-only guard для query_orders/query_agg.
 * Разрешает ровно один оператор SELECT. Запрещает:
 *  - любые модификации (INSERT/UPDATE/DELETE/MERGE/TRUNCATE/ALTER/CREATE/DROP/GRANT/...),
 *  - второй оператор (мульти-стейтменты, включая ';' внутри строковых литералов),
 *  - комментарии-обфускации (вырезаются до проверки запрещённых слов),
 *  - вложенные подзапросы вне тел WITH,
 *  - табличные функции ClickHouse (remote/url/s3/file/...) и системные схемы,
 *  - таблицы вне разрешённого списка — включая списки через запятую (FROM payments, secret),
 *  - pg_sleep, pg_read_file и прочие функции-ловушки (включая пробел между именем и скобкой).
 * Граница слов: слово deleted не ловится как delete.
 * LIMIT: добавляется при отсутствии; объявленный больше maxRows ограничивается maxRows
 * (переполнение числа трактуется как заведомо большой LIMIT).
 * Все паттерны компилируются один раз при загрузке класса.
 */
public final class SqlGuard {

    private static final Pattern FORBIDDEN_WORDS_PATTERN = Pattern.compile(
            "\\b(?:insert|update|delete|merge|truncate|alter|create|drop|grant|revoke|copy|call|do|"
                    + "set|reset|vacuum|analyze|explain|listen|notify|into)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Функции-ловушки и табличные функции: единый список паттернов с необязательным пробелом перед '(' */
    private static final List<Pattern> FORBIDDEN_FUNCTION_PATTERNS = Stream.of(
                    "pg_sleep", "pg_read_file", "pg_ls_dir", "pg_terminate_backend", "lo_import",
                    "dblink", "pg_execute_from_sql", "pg_advisory_lock",
                    "remote", "remotesecure", "url", "s3", "file", "input", "mysql", "postgresql",
                    "cluster", "clusterallreplicas", "values")
            .map(fn -> Pattern.compile("\\b" + fn + "\\s*\\(", Pattern.CASE_INSENSITIVE))
            .toList();

    private static final Set<String> SYSTEM_SCHEMAS = Set.of("information_schema", "pg_catalog", "system");

    private static final Pattern SELECT_PREFIX =
            Pattern.compile("^\\s*(with|select)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern CTE_NAME =
            Pattern.compile("\\bwith\\s+([a-z_][a-z_0-9]*)\\s+as\\s*\\(", Pattern.CASE_INSENSITIVE);

    private static final Pattern SUBQUERY =
            Pattern.compile("\\(\\s*select\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern CTE_BODY =
            Pattern.compile("\\bas\\s*\\(\\s*select\\b", Pattern.CASE_INSENSITIVE);

    /**
     * Список таблиц после FROM/JOIN: через запятую, с необязательными алиасами (AS или без).
     * Алиас-токен не прерывает разбор: сегменты списка нарезаются по запятым, а таблица —
     * первый токен сегмента. WHERE/ON не содержат запятых сразу за таблицей, поэтому
     * их части в группу не попадают.
     */
    private static final Pattern TABLE_REF =
            Pattern.compile("\\b(?:from|join)\\s+([a-z_][a-z_0-9]*(?:\\.[a-z_][a-z_0-9]*)*"
                            + "(?:\\s+(?:as\\s+)?[a-z_][a-z_0-9]*)?"
                            + "(?:\\s*,\\s*[a-z_][a-z_0-9]*(?:\\.[a-z_][a-z_0-9]*)*"
                            + "(?:\\s+(?:as\\s+)?[a-z_][a-z_0-9]*)?)*)",
                    Pattern.CASE_INSENSITIVE);

    private static final Pattern LIMIT_CLAUSE =
            Pattern.compile("\\blimit\\s+(\\d+)\\b", Pattern.CASE_INSENSITIVE);

    private static final Set<String> DEFAULT_TABLES = Set.of("payments");
    private static final int DEFAULT_LIMIT = 100;

    private SqlGuard() {}

    /** Для тестов: лимит 100 и таблица payments. Прод-код вызывает check(sql, maxRows, allowedTables). */
    public static SqlGuardCheck check(String sql) {
        return check(sql, DEFAULT_LIMIT, DEFAULT_TABLES);
    }

    public static SqlGuardCheck check(String sql, int maxRows, Set<String> allowedTables) {
        if (StringUtils.isBlank(sql)) {
            return new SqlGuardCheck(false, "Пустой запрос", null);
        }

        SqlGuardCleaned cleaned = stripComments(sql);
        String flat = StringUtils.normalizeSpace(cleaned.text());

        if (!SELECT_PREFIX.matcher(flat).find()) {
            return new SqlGuardCheck(false, "Разрешён только одиночный SELECT (или WITH ... SELECT)", null);
        }

        if (hasUnquotedSemicolon(flat)) {
            return new SqlGuardCheck(false, "Обнаружен второй оператор (мульти-стейтмент запрещён)", null);
        }

        String lowered = flat.toLowerCase(Locale.ROOT);

        if (FORBIDDEN_WORDS_PATTERN.matcher(flat).find()) {
            return new SqlGuardCheck(false, "Запрещённое слово в запросе", null);
        }

        for (Pattern functionPattern : FORBIDDEN_FUNCTION_PATTERNS) {
            if (functionPattern.matcher(flat).find()) {
                return new SqlGuardCheck(false, "Запрещённая функция", null);
            }
        }

        for (String schema : SYSTEM_SCHEMAS) {
            if (lowered.contains(schema + ".")) {
                return new SqlGuardCheck(false, "Системные схемы запрещены: " + schema, null);
            }
        }

        if (countMatches(SUBQUERY, flat) > countMatches(CTE_BODY, flat)) {
            return new SqlGuardCheck(false, "Вложенные подзапросы запрещены (разрешены только тела WITH)", null);
        }

        Set<String> allowedLower = allowedTables.stream()
                .map(table -> table.toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(HashSet::new));
        Matcher cte = CTE_NAME.matcher(flat);
        while (cte.find()) {
            allowedLower.add(cte.group(1).toLowerCase(Locale.ROOT));
        }

        Matcher tables = TABLE_REF.matcher(flat);
        while (tables.find()) {
            for (String segment : tables.group(1).split(",")) {
                String table = segment.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
                if (!allowedLower.contains(table)) {
                    return new SqlGuardCheck(false, "Таблица не входит в разрешённый список: " + table, null);
                }
            }
        }

        return new SqlGuardCheck(true, null, ensureLimit(flat, maxRows));
    }

    static SqlGuardCleaned stripComments(String sql) {
        boolean hadComments = false;
        StringBuilder out = new StringBuilder();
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
            if (!inSingle && !inDouble) {
                if (i + 1 < sql.length() && c == '/' && sql.charAt(i + 1) == '*') {
                    hadComments = true;
                    int end = sql.indexOf("*/", i + 2);
                    i = (end >= 0) ? end + 2 : sql.length();
                    out.append(' ');
                    continue;
                }
                if (c == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                    hadComments = true;
                    while (i < sql.length() && sql.charAt(i) != '\n') {
                        i++;
                    }
                    continue;
                }
                if (c == '#') {
                    hadComments = true;
                    while (i < sql.length() && sql.charAt(i) != '\n') {
                        i++;
                    }
                    continue;
                }
            }
            out.append(c);
            i++;
        }
        return new SqlGuardCleaned(out.toString(), hadComments);
    }

    static boolean hasUnquotedSemicolon(String sql) {
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inBacktick = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (c == '`' && !inSingle && !inDouble) {
                inBacktick = !inBacktick;
            } else if (c == ';' && !inSingle && !inDouble && !inBacktick) {
                return true;
            }
        }
        return false;
    }

    static String ensureLimit(String sql, int maxRows) {
        Matcher m = LIMIT_CLAUSE.matcher(sql);
        if (m.find()) {
            // Переполнение или мусор → MAX_VALUE → гарантированный кламп к maxRows
            int declared = NumberUtils.toInt(m.group(1), Integer.MAX_VALUE);
            if (declared <= maxRows) {
                return sql;
            }
            return new StringBuilder(sql).replace(m.start(1), m.end(1), String.valueOf(maxRows)).toString();
        }
        return sql + " LIMIT " + maxRows;
    }

    private static long countMatches(Pattern pattern, String text) {
        return pattern.matcher(text).results().count();
    }
}
