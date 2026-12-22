package dev.example.mcpobs.agent;

/** Ответ агента: текст, число шагов и признак исчерпания токенного бюджета. */
public record AgentAnswer(String answer, int stepsUsed, boolean budgetExceeded) {}
