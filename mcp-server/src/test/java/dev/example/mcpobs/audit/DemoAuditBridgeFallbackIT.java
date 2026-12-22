package dev.example.mcpobs.audit;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * IT: Kafka недоступна (порт 8742 в application-it.yml), DemoAuditBridge переходит
 * в fallback, счётчик audit.fallback.count растёт.
 * Профили: demo (активирует DemoAuditBridge) + it (конфиг с недоступной Kafka).
 * @ActiveProfiles перекрывает spring.profiles.active из properties, поэтому
 * demo задан именно здесь, а не в @SpringBootTest.
 */
@SpringBootTest
@ActiveProfiles({"demo", "it"})
@Import(DemoAuditBridgeFallbackIT.TestRegistries.class)
@Tag("it")
class DemoAuditBridgeFallbackIT {

    @Autowired
    AuditBridge auditBridge;

    @Autowired
    MeterRegistry registry;

    /** Реестр объявлен явно: тест не зависит от автоконфигурации Micrometer и индексации контекста в IDE. */
    @TestConfiguration
    static class TestRegistries {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }

    /**
     * registry.find(...).counter() возвращает @Nullable Counter (не Optional),
     * поэтому значения читаем с явной null-проверкой.
     */
    private double fallbackCount() {
        var counter = registry.find("audit.fallback.count").counter();
        return counter == null ? 0.0 : counter.count();
    }

    @Test
    void kafkaUnavailable_fallbackCounterIncrements() {
        double before = fallbackCount();

        auditBridge.record("query_orders", "SELECT 1", "OK", 5);

        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertTrue(fallbackCount() > before));
    }
}
