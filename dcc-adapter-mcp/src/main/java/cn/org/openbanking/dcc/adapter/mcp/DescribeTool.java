package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code describe}: full definition of one concept, dictionary or entity version. */
@Component
public final class DescribeTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"kind":{"type":"string","description":"类型 CONCEPT/DICTIONARY/ENTITY"},"code":{"type":"string","description":"语义化 code，如 customer"},"version":{"type":"string","description":"可选实体版本，如 1.2.0"}},"required":["kind","code","version"]}
            """;

    private final DescribeUseCase describe;
    private final McpProtocolMapper mapper;

    public DescribeTool(DescribeUseCase describe, McpProtocolMapper mapper) {
        this.describe = describe;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "describe";
    }

    @Override
    public String title() {
        return "详情";
    }

    @Override
    public String description() {
        return """
                什么时候用：拿到 code 后看完整定义，或读取实体的某个具体版本。
                什么时候不用：只知道自然语言描述 → 先 search；要判断谁在引用 → impact。
                一个示例：{"kind":"ENTITY","code":"customer","version":"1.2.0"}
                错误码：NOT_FOUND、VALIDATION_FAILED。返回的 references 已内联字典项的 code、dataType 与约束。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.describe(describe.execute(new DescribeUseCase.Command(
                mapper.kind(DccToolSupport.requiredString(arguments, "kind")),
                DccToolSupport.requiredString(arguments, "code"),
                DccToolSupport.optionalString(arguments, "version")))));
    }
}
