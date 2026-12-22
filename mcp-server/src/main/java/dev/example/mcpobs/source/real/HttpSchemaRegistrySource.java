package dev.example.mcpobs.source.real;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.example.mcpobs.config.RestClientFactory;
import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SourcesSchemaRegistry;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolResultStatus;
import dev.example.mcpobs.source.SchemaRegistrySource;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Schema Registry (Confluent-совместимый API): /subjects и /subjects/{s}/versions/latest.
 * Кэшируются только успешные ответы: ошибка не застревает в кэше на TTL —
 * после восстановления сервиса следующий вызов сразу пойдёт в источник.
 */
@Component
@Profile("real")
public class HttpSchemaRegistrySource implements SchemaRegistrySource {

    private static final ParameterizedTypeReference<List<String>> LIST_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final String SUBJECTS_KEY = "__subjects__";
    private static final Duration DEFAULT_TTL = Duration.ofSeconds(60);
    private static final int MAX_CACHE_SIZE = 200;

    private final RestClient http;
    private final Cache<String, ToolResult> cache;

    public HttpSchemaRegistrySource(RestClientFactory restClientFactory, SourcesProperties props) {
        SourcesSchemaRegistry cfg = props.schemaRegistry();
        this.http = restClientFactory.forUrl(cfg.url(), "sources.schema-registry.url", cfg.requestTimeout());
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(ObjectUtils.defaultIfNull(cfg.cacheTtl(), DEFAULT_TTL))
                .maximumSize(MAX_CACHE_SIZE)
                .build();
    }

    @Override
    public ToolResult subjects() {
        return cachedOrFetch(SUBJECTS_KEY, "/subjects", LIST_TYPE);
    }

    @Override
    public ToolResult latestSchema(String subject) {
        return cachedOrFetch(subject, "/subjects/" + subject + "/versions/latest", MAP_TYPE);
    }

    private <T> ToolResult cachedOrFetch(String cacheKey, String path, ParameterizedTypeReference<T> type) {
        ToolResult cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }
        ToolResult fresh = fetch(path, type);
        if (fresh.status() == ToolResultStatus.OK) {
            cache.put(cacheKey, fresh);
        }
        return fresh;
    }

    private <T> ToolResult fetch(String path, ParameterizedTypeReference<T> type) {
        try {
            T body = http.get().uri(path).retrieve().body(type);
            if (body instanceof List<?> list) {
                return ToolResult.ok(JsonUtils.json(Map.of("subjects", list)));
            }
            return ToolResult.ok(JsonUtils.MAPPER.valueToTree(body));
        } catch (Exception e) {
            return ToolResult.error("SCHEMA_REGISTRY_UNAVAILABLE", JsonUtils.safeMessage(e));
        }
    }
}
