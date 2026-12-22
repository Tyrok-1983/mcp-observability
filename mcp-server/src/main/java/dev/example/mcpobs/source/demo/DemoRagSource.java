package dev.example.mcpobs.source.demo;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.RagDoc;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.RagSource;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Demo-RAG: корпус документации берётся из sources.rag.corpus (единая точка конфигурации),
 * деградация по circuit breaker. Демо-семантика: LLM-ответы недоступны — только поиск;
 * если даже он падает, тул возвращает DEGRADED с подсказкой агенту.
 * Матчинг: запрос разбивается на токены, документ считается найденным, если хотя бы
 * один токен встречается в тексте или заголовке (anyMatch; для строгого режима — allMatch).
 */
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DemoRagSource implements RagSource {

    private final SourcesProperties props;

    @Override
    @Retry(name = "rag")
    @CircuitBreaker(name = "rag", fallbackMethod = "fallback")
    public ToolResult search(String query, int topK) {
        List<RagDoc> corpus = props.rag().corpus();
        if (CollectionUtils.isEmpty(corpus)) {
            return ToolResult.ok(JsonUtils.json(Map.of("results", List.of())));
        }
        String[] tokens = StringUtils.split(StringUtils.lowerCase(query));
        if (ArrayUtils.isEmpty(tokens)) {
            return ToolResult.ok(JsonUtils.json(Map.of("results", List.of())));
        }
        List<RagDoc> hits = corpus.stream()
                .filter(doc -> matches(doc, tokens))
                .limit(Math.max(topK, 1))
                .toList();
        return ToolResult.ok(JsonUtils.json(Map.of("results", hits)));
    }

    private static boolean matches(RagDoc doc, String[] tokens) {
        String text = StringUtils.lowerCase(doc.text());
        String title = StringUtils.lowerCase(doc.title());
        return Arrays.stream(tokens).anyMatch(token ->
                StringUtils.contains(text, token) || StringUtils.contains(title, token));
    }

    private ToolResult fallback(String query, int topK, Throwable t) {
        return ToolResult.degraded(
                JsonUtils.json(Map.of("results", List.of())),
                "RAG-корпус недоступен (circuit breaker), возвращён пустой результат");
    }
}
