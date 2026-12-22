package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.SchemaRegistrySource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 3: read_schema — Schema Registry с кэшем. Субъекты и последняя схема. */
@Component
@RequiredArgsConstructor
public class ReadSchemaTool {

    private final ToolRunner runner;
    private final SchemaRegistrySource source;

    @Tool(description = """
            Читает схемы из Schema Registry.

            Известные субъекты: orders-value, payments-value, users-value.
            orders-value на v2: по сравнению с v1 добавлено nullable поле loyalty_id (тип [null, long], default null) —
            эволюция совместима, читательские сервисы v1 продолжают работать.
            Схемы кэшируются; TTL — sources.schema-registry.cache-ttl-seconds.
            """)
    public ToolResult readSchema(
            @ToolParam(description = "Имя субъекта (например, orders-value) или пусто для списка субъектов",
                    required = false) String subject) {
        return runner.run("read_schema", StringUtils.defaultIfBlank(subject, "(list)"),
                () -> StringUtils.isBlank(subject) ? source.subjects() : source.latestSchema(subject));
    }
}
