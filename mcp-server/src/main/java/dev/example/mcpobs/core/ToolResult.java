package dev.example.mcpobs.core;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Результат тула: структурированная ошибка вместо исключения —
 * агент всегда получает машиночитаемый ответ.
 */
public record ToolResult(ToolResultStatus status, JsonNode data, String message, List<String> warnings) {

    public static ToolResult ok(JsonNode data) {
        return new ToolResult(ToolResultStatus.OK, data, null, List.of());
    }

    public static ToolResult degraded(JsonNode data, String warning) {
        return new ToolResult(ToolResultStatus.DEGRADED, data, warning, List.of(warning));
    }

    public static ToolResult error(String code, String message) {
        return new ToolResult(ToolResultStatus.ERROR, JsonUtils.json(Map.of(
                "code", code, "message", message)), code + ": " + message, List.of());
    }

    public static ToolResult notConfigured(String component) {
        return error("NOT_CONFIGURED", component + " не настроен в properties текущего профиля");
    }
}
