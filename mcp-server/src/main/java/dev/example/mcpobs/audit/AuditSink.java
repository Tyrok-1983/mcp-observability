package dev.example.mcpobs.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Fallback-мост аудита без инфраструктуры: пишет события в структурный лог.
 * Активен только когда профиль не задан вовсе; в demo/real используются
 * DemoAuditBridge/RealAuditBridge — иначе возникал конфликт бинов AuditBridge.
 */
@Component
@Profile("default")
public class AuditSink implements AuditBridge {

    private static final Logger log = LoggerFactory.getLogger("mcp.audit");

    @Override
    public void record(String tool, String args, String status, long elapsedMs) {
        log.info("AUDIT tool={} status={} elapsedMs={} args={}", tool, status, elapsedMs, args);
    }
}
