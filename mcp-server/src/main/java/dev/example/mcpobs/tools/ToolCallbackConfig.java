package dev.example.mcpobs.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Регистрация тулов: один и тот же список выдаётся MCP-серверу (SSE)
 * и агент-оркестратору (через ToolCatalog) — рассинхрона нет.
 */
@Configuration
public class ToolCallbackConfig {

    @Bean
    public List<ToolCallback> toolCallbacks(QueryOrdersTool queryOrders,
                                            QueryMetricsTool queryMetrics,
                                            ReadSchemaTool readSchema,
                                            QueryAggTool queryAgg,
                                            SearchDocsTool searchDocs,
                                            CreatePaymentTool createPayment,
                                            GetPaymentTool getPayment,
                                            ServiceStatusTool serviceStatus) {
        return List.of(MethodToolCallbackProvider.builder()
                .toolObjects(queryOrders, queryMetrics, readSchema, queryAgg,
                        searchDocs, createPayment, getPayment, serviceStatus)
                .build()
                .getToolCallbacks());
    }
}
