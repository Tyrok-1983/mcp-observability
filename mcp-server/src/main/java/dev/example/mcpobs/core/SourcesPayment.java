package dev.example.mcpobs.core;

import java.time.Duration;
import java.util.List;

/** Конфиг payment: sources.payment.* (real gRPC и параметры demo-стаба). */
public record SourcesPayment(String target, Duration deadline, Duration keepalive,
                             List<String> allowedCurrencies, Duration workerDelay, int streamLimit) {}
