package dev.example.mcpobs.core;

import org.apache.commons.lang3.StringUtils;

import java.time.Duration;

/** Конфиг Trino: sources.trino.*; пустой префикс даёт дефолт "catalog". */
public record SourcesTrino(String url, String user, Duration queryTimeout,
                           String catalogPrefix, int maxRows) {

    public SourcesTrino {
        catalogPrefix = StringUtils.defaultIfBlank(catalogPrefix, "catalog");
    }
}
