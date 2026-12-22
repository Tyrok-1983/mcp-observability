package dev.example.mcpobs.config;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * MCP-провайдер: spring-ai-starter-mcp-server-webmvc автоматически подхватывает
 * ToolCallbackProvider-бины и экспортирует тула через SSE endpoint (/sse, /mcp/message).
 */
@Configuration
public class McpToolsProvider {

    @Bean
    ToolCallbackProvider toolCallbackProvider(List<ToolCallback> toolCallbacks) {
        return () -> toolCallbacks.toArray(new ToolCallback[0]);
    }
}
