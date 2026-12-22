package dev.example.mcpobs.tools;

import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.core.SourcesRag;
import dev.example.mcpobs.core.ToolResult;
import dev.example.mcpobs.core.ToolRunner;
import dev.example.mcpobs.source.RagSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Тул 5: search_docs — RAG по внутренней документации; при недоступности — DEGRADED. */
@Component
@RequiredArgsConstructor
public class SearchDocsTool {

    private final ToolRunner runner;
    private final RagSource source;
    private final SourcesProperties props;

    @Tool(description = """
            Семантический поиск по внутренней документации (RAG).

            ВАЖНО: если RAG-сервис недоступен, тул вернёт статус DEGRADED с пустым results —
            не считайте это ошибкой ваших данных; сообщите пользователю, что документация
            временно недоступна. Ответ LLM может отсутствовать — только найденные фрагменты.
            """)
    public ToolResult searchDocs(
            @ToolParam(description = "Поисковый запрос на естественном языке") String query,
            @ToolParam(description = "Сколько фрагментов вернуть (1..max-top-k из properties)", required = false)
            Integer topK) {
        SourcesRag cfg = props.rag();
        int requested = ObjectUtils.defaultIfNull(topK, cfg.topK());
        final int resolvedTopK = Math.clamp(requested, 1, cfg.maxTopK());
        return runner.run("search_docs", query, () -> source.search(query, resolvedTopK));
    }
}
