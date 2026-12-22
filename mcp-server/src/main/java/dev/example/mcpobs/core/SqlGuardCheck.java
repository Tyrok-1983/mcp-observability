package dev.example.mcpobs.core;

/** Результат проверки SqlGuard: разрешение, причина отказа и нормализованный запрос. */
public record SqlGuardCheck(boolean allowed, String reason, String normalized) {}
