package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code apply}: create or extend metadata after validation. */
@Component
public final class ApplyTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"kind":{"type":"string","description":"类型 CONCEPT/DICTIONARY/ENTITY"},"payload":{"type":"object","description":"定义载荷对象"},"mode":{"type":"string","description":"CREATE 或 EXTEND，默认 CREATE"},"message":{"type":"string","description":"commit 风格的变更说明，必填"}},"required":["kind","payload","mode","message"]}
            """;

    private final ApplyUseCase apply;
    private final McpProtocolMapper mapper;

    public ApplyTool(ApplyUseCase apply, McpProtocolMapper mapper) {
        this.apply = apply;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "apply";
    }

    @Override
    public String title() {
        return "写入";
    }

    @Override
    public String description() {
        return """
                什么时候用：确认要创建或扩展元数据时写入。
                什么时候不用：只想检查 → validate；只要看定义 → describe。
                一个示例：{"kind":"ENTITY","payload":{"code":"customer","conceptCode":"customer","fields":[]},"mode":"CREATE","message":"feat(customer): add entity"}
                错误码：CODE_DUPLICATE、CONSTRAINT_LOOSER、EXTENDS_CYCLE、BREAKING_REQUIRES_APPROVAL。
                message 必填且用 commit 风格；BREAKING 只返回 changeRequestId，不写新版本。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.apply(apply.execute(mapper.applyCommand(
                DccToolSupport.requiredString(arguments, "kind"),
                DccToolSupport.requiredMap(arguments, "payload"),
                DccToolSupport.optionalString(arguments, "mode"),
                DccToolSupport.requiredString(arguments, "message")))));
    }
}
