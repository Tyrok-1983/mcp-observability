package dev.example.mcpobs.audit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Real-мост аудита: стыковка с audit-starter проекта 4.

 * Стартер проекта 4 экспортирует фасад AuditFacade (dev.example.audit.AuditFacade)
 * с сигнатурой emit(AuditEvent). Для включения:
 *   1) инициализируйте submodule: git submodule update --init --recursive;
 *   2) соберите стартер и снимите зависимость в mcp-server/pom.xml (уже добавлена);
 *   3) замените тело record() на facade.emit(...), сохранив topic audit-events
 *      и формат AuditEvent (ts, tool, args, status, elapsed_ms).
 * Пока facade не подключён, real-мост пишет событие в структурный лог —
 * событие не теряется, но и не уходит в Kafka.
 */
@Component
@Profile("real")
@Slf4j
public class RealAuditBridge implements AuditBridge {

    @Override
    public void record(String toolName, String args, String status, long elapsedMs) {
        log.info("audit event: tool={} status={} elapsed_ms={} args={}", toolName, status, elapsedMs, args);
        // TODO(stub): заменить на facade.emit(AuditEvent.of(toolName, args, status, elapsedMs))
    }
}
