package dev.example.mcpobs.config;

import java.util.Set;

/** Готовая политика SqlGuard для источника: лимит строк + allowlist таблиц. */
public record SqlGuardPolicy(int maxRows, Set<String> allowedTables) {
    public SqlGuardPolicy {
        allowedTables = Set.copyOf(allowedTables);
    }
}
