package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** Trino под ролью analyst: только catalog-префиксированные запросы. */
public interface TrinoSource {
    ToolResult query(String sql);
}
