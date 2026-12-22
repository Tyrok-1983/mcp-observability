package dev.example.mcpobs.source.real;

import dev.example.mcpobs.config.RestClientFactory;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SourcesRag;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.source.RagSource;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * RAG через REST (проект 5, iikuznica-rag): POST /search {query, topK}.
 * Снисходительный парсинг: принимает и {results:[...]}, и [{...}], и пустой ответ.
 * Деградация: @Retry + @CircuitBreaker; при fallback возвращаем DEGRADED с пустым набором.
 * Внутри метода нет try/catch: исключение должно дойти до аспектов resilience4j,
 * иначе ретраи и breaker не срабатывают.
 */
@Component
@Profile("real")
public class RestRagSource implements RagSource {

    private final RestClient http;
    private final SourcesRag cfg;

    public RestRagSource(RestClientFactory restClientFactory, SourcesProperties props) {
        this.cfg = props.rag();
        this.http = restClientFactory.forUrl(cfg.url(), "sources.rag.url", cfg.requestTimeout());
    }

    @Override
    @Retry(name = "rag")
    @CircuitBreaker(name = "rag", fallbackMethod = "fallback")
    public ToolResult search(String query, int topK) {
        Map<String, Object> body = Map.of("query", query, "topK", topK > 0 ? topK : cfg.topK());
        Object resp = http.post()
                .uri("/search")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().body(Object.class);
        return ToolResult.ok(JsonUtils.MAPPER.valueToTree(parseLenient(resp)));
    }

    private ToolResult fallback(String query, int topK, Throwable t) {
        return ToolResult.degraded(
                JsonUtils.json(Map.of("results", List.of())),
                "RAG-сервис недоступен (circuit breaker), возвращён пустой результат");
    }

    /** Снисходительный парсинг: любые формы ответа превращаются в список фрагментов (pattern switch). */
    public static List<?> parseLenient(Object resp) {
        return switch (resp) {
            case null -> List.of();
            case List<?> list -> list;
            case Map<?, ?> map when map.get("results") != null -> asList(map.get("results"));
            case Map<?, ?> map when map.get("hits") != null -> asList(map.get("hits"));
            case Map<?, ?> map -> List.of(map);
            default -> List.of();
        };
    }

    private static List<?> asList(Object value) {
        return value instanceof List<?> list ? list : List.of(value);
    }
}
