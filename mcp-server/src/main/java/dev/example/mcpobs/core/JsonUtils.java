package dev.example.mcpobs.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;

public final class JsonUtils {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonUtils() {}

    public static JsonNode json(Object o) {
        return MAPPER.valueToTree(o);
    }

    public static JsonNode arrayOfRows(List<Map<String, Object>> rows) {
        return MAPPER.valueToTree(rows);
    }

    public static String writeString(Object o) {
        try {
            return MAPPER.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Не удалось сериализовать объект в JSON", e);
        }
    }

    /** Сообщение исключения или имя класса, если message пуст. */
    public static String safeMessage(Throwable e) {
        return StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName());
    }
}
