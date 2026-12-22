package dev.example.mcpobs.agent;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AgentController {

    private final AgentOrchestrator orchestrator;

    public AgentController(AgentOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @Operation(summary = "Задать вопрос агенту наблюдаемости")
    @PostMapping("/agent/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request) {
        var a = orchestrator.ask(request.question());
        return new AskResponse(a.answer(), a.stepsUsed(), a.budgetExceeded());
    }
}
