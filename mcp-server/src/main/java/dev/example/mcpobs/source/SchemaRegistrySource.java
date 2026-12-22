package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** Schema Registry: список subject'ов и последняя схема (с кэшем Caffeine). */
public interface SchemaRegistrySource {
    ToolResult subjects();
    ToolResult latestSchema(String subject);
}
