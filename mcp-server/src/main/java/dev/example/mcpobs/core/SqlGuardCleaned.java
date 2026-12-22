package dev.example.mcpobs.core;

/** Промежуточный результат вырезания комментариев из SQL: текст и признак наличия комментариев. */
record SqlGuardCleaned(String text, boolean hadComments) {}
