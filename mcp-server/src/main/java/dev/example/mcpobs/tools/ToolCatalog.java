package dev.example.mcpobs.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Каталог тулов: один общий список используется MCP-сервером и агент-циклом.
 * Индекс по имени — поиск тула за O(1) вместо скана списка на каждом шаге агента.
 */
@Component
public class ToolCatalog {

    private final List<ToolCallback> callbacks;
    private final Map<String, ToolCallback> byName;

    public ToolCatalog(List<ToolCallback> callbacks) {
        this.callbacks = List.copyOf(callbacks);
        this.byName = this.callbacks.stream()
                .collect(Collectors.toUnmodifiableMap(c -> c.getToolDefinition().name(), Function.identity()));
    }

    public ToolCallback find(String name) {
        return byName.get(name);
    }

    public List<ToolCallback> all() {
        return callbacks;
    }

    public List<String> names() {
        return callbacks.stream().map(c -> c.getToolDefinition().name()).toList();
    }
}
