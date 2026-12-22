package dev.example.mcpobs.source;

import dev.example.mcpobs.core.ToolResult;

/** RAG-сервис: семантический поиск по внутренней документации. */
public interface RagSource {
    ToolResult search(String query, int topK);
}
