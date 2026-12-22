package dev.example.mcpobs.core;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Все адреса, таймауты и лимиты — только из properties (application.yml).
 * Поле без значения даёт структурированную ошибку "не настроено" (NOT_CONFIGURED),
 * а не падение при старте: реальные значения известны только в запущенном профиле.
 */
@ConfigurationProperties(prefix = "sources")
public record SourcesProperties(
        SourcesClickHouse clickhouse,
        SourcesPrometheus prometheus,
        SourcesSchemaRegistry schemaRegistry,
        SourcesTrino trino,
        SourcesRag rag,
        SourcesPayment payment
) {

    /** Проверка обязательного значения: незаданное — структурированная ошибка NOT_CONFIGURED. */
    public static String require(String value, String name) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("NOT_CONFIGURED: " + name + " не задан в properties текущего профиля");
        }
        return value;
    }
}
