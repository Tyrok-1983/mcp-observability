package dev.example.mcpobs.audit;

import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Конфигурация аудита: topic Kafka и обрезка args (audit.topic, audit.args-max-length).
 */
@ConfigurationProperties(prefix = "audit")
public record AuditProperties(String topic, int argsMaxLength, AuditFallbackProperties fallback) {

    public AuditProperties {
        if (StringUtils.isBlank(topic)) {
            topic = "audit-events";
        }
        if (argsMaxLength <= 0) {
            argsMaxLength = 512;
        }
    }
}
