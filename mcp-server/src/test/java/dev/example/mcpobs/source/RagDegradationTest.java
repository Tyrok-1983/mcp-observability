package dev.example.mcpobs.source;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolResultStatus;
import dev.example.mcpobs.source.real.RestRagSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Деградация RAG: circuit breaker → DEGRADED, снисходительный парсинг. */
class RagDegradationTest {

    @Test
    void lenientParsing_listResponse() {
        Object resp = List.of(Map.of("title", "t"));
        var parsed = RestRagSource.parseLenient(resp);
        assertTrue(parsed instanceof List<?>);
    }

    @Test
    void lenientParsing_mapResults() {
        var parsed = RestRagSource.parseLenient(Map.of("results", List.of(1)));
        assertTrue(parsed instanceof List<?>);
    }

    @Test
    void lenientParsing_nullAndUnknown() {
        assertEquals(List.of(), RestRagSource.parseLenient(null));
        var single = RestRagSource.parseLenient(Map.of("foo", 1));
        assertTrue(single instanceof List<?>);
    }

    @Test
    void degradedToolResult_carriesWarning() {
        ToolResult r = ToolResult.degraded(JsonUtils.json(Map.of("results", List.of())), "RAG недоступен");
        assertEquals(ToolResultStatus.DEGRADED, r.status());
        assertTrue(r.message().contains("недоступен") || r.warnings().get(0).contains("недоступен"));
    }
}
