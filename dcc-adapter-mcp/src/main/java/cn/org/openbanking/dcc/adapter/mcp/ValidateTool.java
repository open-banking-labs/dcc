package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code validate}: read-only self-check before writing. */
@Component
public final class ValidateTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"kind":{"type":"string","description":"类型 CONCEPT/DICTIONARY/ENTITY"},"payload":{"type":"object","description":"定义载荷对象"},"baseVersion":{"type":"string","description":"可选基线版本"}},"required":["kind","payload","baseVersion"]}
            """;

    private final ValidateUseCase validate;
    private final McpProtocolMapper mapper;

    public ValidateTool(ValidateUseCase validate, McpProtocolMapper mapper) {
        this.validate = validate;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "validate";
    }

    @Override
    public String title() {
        return "校验";
    }

    @Override
    public String description() {
        return """
                什么时候用：提交前自检，或预判一次变更是不是破坏性的；不落库、无副作用。
                什么时候不用：已经确定要写入 → apply（它内部会校验）。
                一个示例：{"kind":"ENTITY","payload":{"code":"customer","fields":[]},"baseVersion":"1.1.0"}
                错误码：VALIDATION_FAILED。违反领域不变量时返回 valid=false 与 violations，不抛异常。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.validate(validate.execute(mapper.validateCommand(
                DccToolSupport.requiredString(arguments, "kind"),
                DccToolSupport.requiredMap(arguments, "payload"),
                DccToolSupport.optionalString(arguments, "baseVersion")))));
    }
}
