package dev.example.mcpobs.audit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Параметры fallback аудита: audit.fallback.* */
@ConfigurationProperties(prefix = "audit.fallback")
public record AuditFallbackProperties(boolean enabled, String file, Duration sendTimeout) {

    public AuditFallbackProperties {
        if (sendTimeout == null || sendTimeout.isNegative() || sendTimeout.isZero()) {
            sendTimeout = Duration.ofSeconds(1);
        }
    }
}
