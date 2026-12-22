package dev.example.mcpobs.audit;

/**
 * Мост на аудит-стартер проекта 4. Real-профиль: события уходят в Kafka topic audit-events
 * (формат и topic — те же, что в проекте 4). Demo-профиль: Kafka-эмуляция + fallback
 * на локальный JSONL с метрикой audit.fallback.count (в real — через resilience4j fallback).
 */
public interface AuditBridge {
    void record(String toolName, String args, String status, long elapsedMs);
}
