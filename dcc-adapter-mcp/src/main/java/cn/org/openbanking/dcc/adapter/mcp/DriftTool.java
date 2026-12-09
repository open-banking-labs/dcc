package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.client.DriftRequest;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code drift}: read-only metadata-side materialization drift check. */
@Component
public final class DriftTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"applicationCode":{"type":"string","description":"应用 code，如 crm"}},"required":["applicationCode"]}
            """;

    private final DriftUseCase drift;
    private final McpProtocolMapper mapper;

    public DriftTool(DriftUseCase drift, McpProtocolMapper mapper) {
        this.drift = drift;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "drift";
    }

    @Override
    public String title() {
        return "漂移检查";
    }

    @Override
    public String description() {
        return """
                什么时候用：已经 map 过并知道 applicationCode，怀疑实体版本过时、载体行缺失或哈希被手改，做只读检查。
                什么时候不用：还没生成映射 → 先 map；需要真实数据库结构或代码差异比对 → 本工具不做，仅检查元数据侧三种规则。
                一个示例：{"applicationCode":"crm"}
                错误码：VALIDATION_FAILED（applicationCode 为空或不合法）。无漂移返回 findings: []；findings 的 kind 为 OUTDATED_VERSION / MISSING_ARTIFACT / HASH_MISMATCH，severity 为 ERROR。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.drift(drift.execute(mapper.driftCommand(
                new DriftRequest(DccToolSupport.requiredString(arguments, "applicationCode"))))));
    }
}
