package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code impact}: read the real reference surface before changing a definition. */
@Component
public final class ImpactTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"kind":{"type":"string","description":"CONCEPT/DICTIONARY/ENTITY"},"code":{"type":"string","description":"目标 code"},"change":{"type":"string","description":"计划变更，如 DEPRECATE/DELETE"}},"required":["kind","code","change"]}
            """;

    private final ImpactUseCase impact;
    private final McpProtocolMapper mapper;

    public ImpactTool(ImpactUseCase impact, McpProtocolMapper mapper) {
        this.impact = impact;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "impact";
    }

    @Override
    public String title() {
        return "影响面";
    }

    @Override
    public String description() {
        return """
                什么时候用：准备改或弃用一个定义之前，先看真实引用面。
                什么时候不用：刚建好且确定没人引用；只想看自身定义 → describe。
                一个示例：{"kind":"DICTIONARY","code":"phone.mobile","change":"DEPRECATE"}
                错误码：NOT_FOUND。total 与 impacts 条数一致，impacts 给出引用方的 kind、code、字段与严重级别。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.impact(impact.execute(mapper.impactCommand(
                DccToolSupport.requiredString(arguments, "kind"),
                DccToolSupport.requiredString(arguments, "code"),
                DccToolSupport.requiredString(arguments, "change")))));
    }
}
