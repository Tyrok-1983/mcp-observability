package dev.example.mcpobs.core;

import java.time.Duration;

/** Конфиг Schema Registry: sources.schema-registry.* */
public record SourcesSchemaRegistry(String url, Duration cacheTtl, Duration requestTimeout) {}
