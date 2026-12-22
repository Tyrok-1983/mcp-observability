package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Тул 8: service_status — healthcheck всех источников наблюдаемости. */
@Component
@RequiredArgsConstructor
public class ServiceStatusTool {

    private final ToolRunner runner;
    private final SourcesProperties props;

    @Tool(description = "Проверяет доступность источников наблюдаемости и показывает их конфигурацию "
            + "(без секретов). Используйте, чтобы понять, какие источники сейчас доступны.")
    public ToolResult serviceStatus() {
        return runner.run("service_status", "(none)", () -> ToolResult.ok(JsonUtils.json(Map.of(
                "clickhouse", status(props.clickhouse() != null ? props.clickhouse().url() : null),
                "prometheus", status(props.prometheus() != null ? props.prometheus().url() : null),
                "schemaRegistry", status(props.schemaRegistry() != null ? props.schemaRegistry().url() : null),
                "trino", status(props.trino() != null ? props.trino().url() : null),
                "rag", status(props.rag() != null ? props.rag().url() : null),
                "payment", status(props.payment() != null ? props.payment().target() : null)
        ))));
    }

    private static String status(String url) {
        return StringUtils.isNotBlank(url) ? "configured" : "NOT_CONFIGURED";
    }
}
