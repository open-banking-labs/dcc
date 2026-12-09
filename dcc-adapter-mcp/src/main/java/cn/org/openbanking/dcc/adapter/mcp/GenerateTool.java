package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code generate}: produce a deliverable derivative artifact. */
@Component
public final class GenerateTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"entityCode":{"type":"string","description":"实体 code"},"entityVersion":{"type":"string","description":"冻结的实体版本"},"applicationCode":{"type":"string","description":"应用 code"},"targetKind":{"type":"string","description":"TABLE/API/MESSAGE"},"targetName":{"type":"string","description":"载体名称"},"format":{"type":"string","description":"DDL/OPENAPI/DTO/VALIDATION"}},"required":["entityCode","entityVersion","applicationCode","targetKind","targetName","format"]}
            """;

    private final GenerateUseCase generate;
    private final McpProtocolMapper mapper;

    public GenerateTool(GenerateUseCase generate, McpProtocolMapper mapper) {
        this.generate = generate;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "generate";
    }

    @Override
    public String title() {
        return "生成";
    }

    @Override
    public String description() {
        return """
                什么时候用：需要一个可落库、可交付的派生产物时。
                什么时候不用：只想看定义 → describe；还没做物化映射 → map。
                一个示例：{"entityCode":"customer","entityVersion":"1.2.0","applicationCode":"crm","targetKind":"TABLE","targetName":"customer","format":"DDL"}
                错误码：NOT_FOUND、GENERATION_FAILED。format ∈ DDL/OPENAPI/DTO/VALIDATION。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.generate(generate.execute(mapper.generateCommand(
                DccToolSupport.requiredString(arguments, "entityCode"),
                DccToolSupport.requiredString(arguments, "entityVersion"),
                DccToolSupport.requiredString(arguments, "applicationCode"),
                DccToolSupport.requiredString(arguments, "targetKind"),
                DccToolSupport.requiredString(arguments, "targetName"),
                DccToolSupport.requiredString(arguments, "format")))));
    }
}
