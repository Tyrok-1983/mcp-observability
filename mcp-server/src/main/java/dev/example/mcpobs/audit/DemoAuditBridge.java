package dev.example.mcpobs.audit;

import dev.example.mcpobs.core.JsonUtils;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Demo-мост аудита: отправляет событие в Kafka (topic из audit.topic) с ожиданием
 * подтверждения не дольше audit.fallback.send-timeout; при недоступности Kafka —
 * fallback на локальный JSONL (audit.fallback.file) и счётчик audit.fallback.count.
 * args очищается от переводов строк и обрезается до audit.args-max-length.
 * Это предохранитель, а не тихая потеря события.
 */
@Component
@Profile("demo")
@RequiredArgsConstructor
@Slf4j
public class DemoAuditBridge implements AuditBridge {

    private final KafkaTemplate<String, String> kafka;
    private final MeterRegistry registry;
    private final AuditProperties props;

    @Override
    public void record(String toolName, String args, String status, long elapsedMs) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("ts", Instant.now().toString());
        event.put("tool", toolName);
        event.put("args", normalize(args, props.argsMaxLength()));
        event.put("status", status);
        event.put("elapsed_ms", elapsedMs);

        try {
            kafka.send(props.topic(), toolName, JsonUtils.writeString(event))
                    .get(props.fallback().sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            fallback(toolName, event, e);
        }
    }

    private void fallback(String toolName, Map<String, Object> event, Exception cause) {
        registry.counter("audit.fallback.count").increment();
        AuditFallbackProperties fb = props.fallback();
        if (fb.enabled() && StringUtils.isNotBlank(fb.file())) {
            try {
                String line = JsonUtils.writeString(event) + "\n";
                Files.writeString(Path.of(fb.file()), line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                log.warn("audit fallback: kafka недоступна ({}), событие тул={} записано в {}",
                        JsonUtils.safeMessage(cause), toolName, fb.file());
                return;
            } catch (IOException io) {
                log.error("audit fallback: не удалось записать файл: {}", JsonUtils.safeMessage(io));
            }
        }
        log.warn("audit fallback: событие тул={} выведено в лог: {}", toolName, event);
    }

    private static String normalize(String args, int maxLength) {
        String s = StringUtils.replaceChars(StringUtils.defaultString(args), "\r\n", "  ");
        return StringUtils.abbreviate(s, maxLength);
    }
}
