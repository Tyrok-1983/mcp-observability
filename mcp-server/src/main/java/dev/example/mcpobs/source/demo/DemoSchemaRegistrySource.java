package dev.example.mcpobs.source.demo;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.SchemaRegistrySource;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Demo-Schema Registry: фиксированные схемы с эволюцией v1 → v2.
 * orders-value: v1 без loyalty_id, v2 добавил loyalty_id (nullable, int64) —
 * учебный пример обратной совместимости.
 */
@Component
@Profile("demo")
public class DemoSchemaRegistrySource implements SchemaRegistrySource {

    private static final String SUBJECT_ORDERS = "orders-value";
    private static final String SUBJECT_PAYMENTS = "payments-value";
    private static final String SUBJECT_USERS = "users-value";

    @Override
    public ToolResult subjects() {
        return ToolResult.ok(JsonUtils.json(Map.of("subjects",
                List.of(SUBJECT_ORDERS, SUBJECT_PAYMENTS, SUBJECT_USERS))));
    }

    @Override
    public ToolResult latestSchema(String subject) {
        return switch (subject) {
            case SUBJECT_ORDERS -> ToolResult.ok(JsonUtils.json(Map.of(
                    "subject", subject, "version", 2,
                    "schemaType", "AVRO",
                    "schema", "{\"type\":\"record\",\"name\":\"Order\",\"fields\":["
                            + "{\"name\":\"order_id\",\"type\":\"string\"},"
                            + "{\"name\":\"user_id\",\"type\":\"string\"},"
                            + "{\"name\":\"amount\",\"type\":\"long\"},"
                            + "{\"name\":\"loyalty_id\",\"type\":[\"null\",\"long\"],\"default\":null}"
                            + "]}")));
            case SUBJECT_PAYMENTS, SUBJECT_USERS -> ToolResult.ok(JsonUtils.json(Map.of(
                    "subject", subject, "version", 1, "schemaType", "AVRO",
                    "schema", "{\"type\":\"record\",\"name\":\"Entity\",\"fields\":[]}")));
            default -> ToolResult.error("SUBJECT_NOT_FOUND", "Неизвестный subject: " + subject);
        };
    }

}
