package cn.org.openbanking.dcc.adapter.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The registry turns DccTool beans into MCP callbacks and rejects duplicate names. */
class McpToolRegistryTest {

    private static final String SCHEMA = """
            {"type":"object","properties":{"message":{"type":"string"}},"required":["message"]}
            """;

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(DuplicateTools.class);

    @Test
    void providerCarriesNameDescriptionSchemaAndCall() {
        DccTool tool = tool("test.echo");
        McpToolRegistry registry = new McpToolRegistry(List.of(tool));

        assertThat(registry.tools()).containsExactly(tool);
        assertThat(registry.find("test.echo")).contains(tool);
        assertThat(registry.find("missing")).isEmpty();

        ToolCallback callback = registry.provider().getToolCallbacks()[0];
        assertThat(callback.getToolDefinition().name()).isEqualTo("test.echo");
        assertThat(callback.getToolDefinition().description()).isEqualTo("测试工具");
        assertThat(callback.getToolDefinition().inputSchema()).isEqualTo(SCHEMA);
        assertThat(callback.call("{\"message\":\"ping\"}")).contains("ping");
    }

    @Test
    void toolsAreRegisteredInNameOrder() {
        McpToolRegistry registry = new McpToolRegistry(List.of(tool("z.tool"), tool("a.tool")));

        assertThat(registry.tools()).extracting(DccTool::name).containsExactly("a.tool", "z.tool");
        assertThat(registry.provider().getToolCallbacks())
                .extracting(callback -> callback.getToolDefinition().name())
                .containsExactly("a.tool", "z.tool");
    }

    @Test
    void duplicateNameFailsConstruction() {
        assertThatThrownBy(() -> new McpToolRegistry(List.of(tool("dup"), tool("dup"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate MCP tool name: dup");
    }

    @Test
    void duplicateNameFailsApplicationStartup() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("Duplicate MCP tool name: dup");
        });
    }

    private static DccTool tool(String name) {
        return new DccTool() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String title() {
                return "测试";
            }

            @Override
            public String description() {
                return "测试工具";
            }

            @Override
            public String inputSchema() {
                return SCHEMA;
            }

            @Override
            public Object call(Map<String, Object> arguments) {
                return Map.of("echo", arguments.get("message"));
            }
        };
    }

    @Configuration(proxyBeanMethods = false)
    @Import(McpToolRegistry.class)
    static class DuplicateTools {

        @Bean
        DccTool firstTool() {
            return tool("dup");
        }

        @Bean
        DccTool secondTool() {
            return tool("dup");
        }
    }
}
