package dev.example.mcpobs.core;

import java.time.Duration;
import java.util.List;

/** Конфиг Prometheus: sources.prometheus.* */
public record SourcesPrometheus(String url, List<String> metricNames, Duration requestTimeout) {}
