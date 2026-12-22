package dev.example.mcpobs.core;

import java.time.Duration;

/** Конфиг ClickHouse: sources.clickhouse.* */
public record SourcesClickHouse(String url, int rowLimit, Duration requestTimeout) {}
