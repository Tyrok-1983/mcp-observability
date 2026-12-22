package dev.example.mcpobs.agent;

import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Лимиты автономного цикла агента (agent.max-steps, agent.token-budget)
 * и системный промпт (agent.system-prompt) — всё из properties.
 */
@ConfigurationProperties(prefix = "agent")
public record AgentProperties(int maxSteps, long tokenBudget, String systemPrompt) {

    public AgentProperties {
        if (maxSteps <= 0) {
            maxSteps = 8;
        }
        if (tokenBudget <= 0) {
            tokenBudget = 20_000;
        }
        if (StringUtils.isBlank(systemPrompt)) {
            throw new IllegalStateException("NOT_CONFIGURED: agent.system-prompt не задан в properties");
        }
    }
}
