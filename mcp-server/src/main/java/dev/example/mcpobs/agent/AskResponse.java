package dev.example.mcpobs.agent;

/** Тело ответа /agent/ask. */
public record AskResponse(String answer, int stepsUsed, boolean budgetExceeded) {}
