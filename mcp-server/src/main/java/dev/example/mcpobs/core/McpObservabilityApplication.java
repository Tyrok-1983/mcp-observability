package dev.example.mcpobs.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "dev.example.mcpobs")
public class McpObservabilityApplication {
    public static void main(String[] args) {
        SpringApplication.run(McpObservabilityApplication.class, args);
    }
}
