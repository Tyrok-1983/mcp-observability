package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** Источник ClickHouse: read-only запросы через SQL (guard-проверенный). */
public interface ClickHouseSource {
    ToolResult query(String sql);
}
