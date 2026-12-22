package dev.example.mcpobs.agent;

import dev.example.mcpobs.tools.ToolCatalog;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ToolsController {

    private final ToolCatalog toolCatalog;

    @Operation(summary = "Список доступных тулов MCP-сервера")
    @GetMapping("/tools")
    public List<String> tools() {
        return toolCatalog.names();
    }
}
