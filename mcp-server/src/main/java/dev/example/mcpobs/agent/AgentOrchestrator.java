package dev.example.mcpobs.agent;

import dev.example.mcpobs.core.JsonUtils;
import dev.example.mcpobs.tools.ToolCatalog;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Автономный агент-оркестратор: internalToolExecutionEnabled=false —
 * модель возвращает ToolCall, тул выполняет сервер, результат возвращается модели.
 * Тулы передаются в ChatOptions как ToolCallback — только так Ollama видит их схемы
 * и может вернуть tool_calls; в системном промпте {tools} остаётся справочной подсказкой.
 * Жёсткий контроль: max-steps и токенный бюджет (эвристика по тексту ответа при отсутствии usage).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentOrchestrator {

    private final ChatModel chatModel;
    private final MeterRegistry registry;
    private final AgentProperties agentProps;
    private final ToolCatalog toolCatalog;

    public AgentAnswer ask(String userQuery) {
        int maxSteps = agentProps.maxSteps();
        long tokenBudget = agentProps.tokenBudget();
        long used = 0;
        List<Message> history = new ArrayList<>();
        history.add(new SystemMessage(systemPrompt()));

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                .internalToolExecutionEnabled(false)
                .toolCallbacks(toolCatalog.all())
                .build();

        for (int step = 0; step < maxSteps; step++) {
            if (used > tokenBudget) {
                registry.counter("mcp.agent.runs", "result", "budget_exceeded").increment();
                return new AgentAnswer("Токенный бюджет исчерпан до ответа. Уточните запрос.", step, true);
            }

            ChatResponse response = chatModel.call(new Prompt(history, chatOptions));
            used += estimateTokens(response);
            AgentAnswer earlyExit = handleResponse(response, step, history);
            if (earlyExit != null) {
                return earlyExit;
            }
        }

        registry.counter("mcp.agent.runs", "result", "max_steps").increment();
        return new AgentAnswer("Превышен лимит шагов (" + maxSteps + "). Часть запроса выполнена.", maxSteps, false);
    }

    /** Промпт из properties; {tools} подставляется из ToolCatalog — список тулов не дублируется вручную. */
    private String systemPrompt() {
        return agentProps.systemPrompt().replace("{tools}", String.join(", ", toolCatalog.names()));
    }

    /** Возвращает AgentAnswer, если цикл завершён (ответ модели или сбой), иначе null — продолжаем с тулами. */
    private AgentAnswer handleResponse(ChatResponse response, int step, List<Message> history) {
        var generation = response.getResult();
        var toolCalls = generation.getOutput().getToolCalls();
        if (CollectionUtils.isEmpty(toolCalls)) {
            log.info("agent.step={} finish, text={}", step, StringUtils.abbreviate(generation.getOutput().getText(), 300));
            registry.counter("mcp.agent.runs", "result", "ok").increment();
            return new AgentAnswer(generation.getOutput().getText(), step + 1, false);
        }
        log.info("agent.step={} toolCalls={}", step,
                toolCalls.stream().map(tc -> tc.name() + "(" + tc.arguments() + ")").toList());
        history.add(AssistantMessage.builder()
                .content(StringUtils.defaultString(generation.getOutput().getText()))
                .toolCalls(toolCalls)
                .build());
        history.add(executeToolCalls(toolCalls));
        return null;
    }

    /** Все ToolResponse одного хода — в одно ToolResponseMessage, как ожидает протокол Spring AI. */
    private ToolResponseMessage executeToolCalls(List<AssistantMessage.ToolCall> toolCalls) {
        List<ToolResponseMessage.ToolResponse> responses = toolCalls.stream()
                .map(this::execute)
                .toList();
        return ToolResponseMessage.builder()
                .responses(responses)
                .build();
    }

    private ToolResponseMessage.ToolResponse execute(AssistantMessage.ToolCall tc) {
        ToolCallback cb = toolCatalog.find(tc.name());
        String resultJson = cb == null
                ? JsonUtils.writeString(Map.of("status", "ERROR", "message", "unknown tool"))
                : cb.call(tc.arguments());
        log.info("agent.toolCall name={} args={} result={}", tc.name(), tc.arguments(),
                StringUtils.abbreviate(resultJson, 300));
        return new ToolResponseMessage.ToolResponse(tc.id(), tc.name(), resultJson);
    }

    /** usage от Ollama приходит не всегда — при его отсутствии эвристика по тексту ответа (char/4). */
    private static long estimateTokens(ChatResponse response) {
        var usage = response.getMetadata().getUsage();
        if (usage != null && usage.getTotalTokens() != null) {
            return usage.getTotalTokens();
        }
        response.getResult();
        String text = response.getResult().getOutput().getText();
        return StringUtils.length(text) / 4;
    }
}
