package dev.example.mcpobs.agent;

import jakarta.validation.constraints.NotBlank;

/** Тело запроса /agent/ask. */
public record AskRequest(@NotBlank String question) {}
