package dev.example.mcpobs.core;

import java.time.Duration;
import java.util.List;

/** Конфиг RAG: sources.rag.* (включая demo-корпус документации RagDoc). */
public record SourcesRag(String url, Duration requestTimeout, int topK, int maxTopK, List<RagDoc> corpus) {

    public SourcesRag {
        topK = topK <= 0 ? 5 : topK;
        maxTopK = maxTopK <= 0 ? 10 : maxTopK;
    }
}
