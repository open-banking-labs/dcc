package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.mcp.DccTool;
import cn.org.openbanking.dcc.adapter.mcp.McpToolRegistry;
import cn.org.openbanking.dcc.client.ToolError;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Adding a DccTool bean is enough: it must show up in the MCP server's tools list and be
 * callable, while the ten contract tools keep their schemas and result JSON shape.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Import(McpToolRegistrationTest.TestToolConfiguration.class)
class McpToolRegistrationTest {

    private static final List<String> CONTRACT_TOOLS = List.of("apply", "describe", "drift", "export",
            "export-status", "generate", "impact", "map", "search", "validate");

    @Autowired
    private McpSyncServer server;

    @Autowired
    @Qualifier("syncTools")
    private List<SyncToolSpecification> specifications;

    @Autowired
    private McpToolRegistry registry;

    @Autowired
    private JsonMapper mapper;

    @Test
    void testOnlyDccToolBeanAppearsInToolsListAndCanBeCalled() {
        List<McpSchema.Tool> tools = server.listTools();
        assertThat(tools).extracting(McpSchema.Tool::name).containsAll(CONTRACT_TOOLS).contains("test.echo");

        McpSchema.Tool echo = tool(tools, "test.echo");
        assertThat(echo.description()).isEqualTo("测试专用工具，只在测试上下文注册。");
        assertThat(echo.inputSchema()).containsEntry("type", "object");
        assertThat(echo.inputSchema().get("properties")).asInstanceOf(
                org.assertj.core.api.InstanceOfAssertFactories.MAP).containsKey("message");

        SyncToolSpecification specification = specifications.stream()
                .filter(item -> item.tool().name().equals("test.echo"))
                .findFirst().orElseThrow();
        McpSyncServerExchange exchange = Mockito.mock(McpSyncServerExchange.class);
        CallToolResult result = specification.callHandler()
                .apply(exchange, new CallToolRequest("test.echo", Map.of("message", "ping")));

        assertThat(result.isError()).isFalse();
        assertThat(result.content()).singleElement().isInstanceOf(TextContent.class);
        assertThat(((TextContent) result.content().get(0)).text()).contains("ping");
    }

    @Test
    void contractToolsKeepTheirSchemas() {
        List<McpSchema.Tool> tools = server.listTools();
        assertThat(tools).extracting(McpSchema.Tool::name).containsAll(CONTRACT_TOOLS);

        for (String name : CONTRACT_TOOLS) {
            McpSchema.Tool tool = tool(tools, name);
            assertThat(tool.description()).as(name).isNotBlank();
            assertThat(tool.inputSchema()).as(name)
                    .containsEntry("$schema", "https://json-schema.org/draft/2020-12/schema")
                    .containsEntry("type", "object");
            assertThat(tool.inputSchema().get("properties")).as(name).isNotNull();
            assertThat(tool.inputSchema().get("required")).as(name).isInstanceOf(List.class);
        }

        assertThat(tool(tools, "search").inputSchema().get("properties")).asInstanceOf(
                        org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsKeys("query", "kinds", "limit");
        assertThat(tool(tools, "export").inputSchema().get("properties")).asInstanceOf(
                        org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsKeys("type", "format", "applicationCode", "codes", "dialect", "templateCode", "baseline");
    }

    @Test
    void successfulAndFailedCallsKeepTheirResultJsonShape() {
        String search = callback("search").call("{\"query\":\"absent.tool.shape\",\"kinds\":[\"DICTIONARY\"]}");
        JsonNode searchNode = mapper.readTree(search);
        assertThat(searchNode.has("results")).isTrue();
        assertThat(searchNode.get("results").isArray()).isTrue();

        JsonNode error = mapper.readTree(callback("export-status").call("{\"id\":\"not-a-uuid\"}"));
        assertThat(error.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(error.get("message").asText()).isNotBlank();
        assertThat(error.has("details")).isTrue();

        Object unknownKind = registry.find("search").orElseThrow()
                .call(Map.of("query", "客户", "kinds", List.of("UNKNOWN")));
        assertThat(unknownKind).isInstanceOf(ToolError.class)
                .extracting("code").isEqualTo("VALIDATION_FAILED");
    }

    private static McpSchema.Tool tool(List<McpSchema.Tool> tools, String name) {
        return tools.stream().filter(item -> item.name().equals(name)).findFirst().orElseThrow();
    }

    private ToolCallback callback(String name) {
        return java.util.Arrays.stream(registry.provider().getToolCallbacks())
                .filter(item -> item.getToolDefinition().name().equals(name))
                .findFirst().orElseThrow();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestToolConfiguration {

        @Bean
        DccTool testEchoTool() {
            return new DccTool() {
                @Override
                public String name() {
                    return "test.echo";
                }

                @Override
                public String title() {
                    return "测试回声";
                }

                @Override
                public String description() {
                    return "测试专用工具，只在测试上下文注册。";
                }

                @Override
                public String inputSchema() {
                    return """
                            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"message":{"type":"string","description":"要回显的内容"}},"required":["message"]}
                            """;
                }

                @Override
                public Object call(Map<String, Object> arguments) {
                    Object message = arguments == null ? null : arguments.get("message");
                    if (message == null || String.valueOf(message).isBlank()) {
                        return new ToolError("VALIDATION_FAILED", "message is required", Map.of());
                    }
                    return Map.of("echo", String.valueOf(message));
                }
            };
        }
    }
}
