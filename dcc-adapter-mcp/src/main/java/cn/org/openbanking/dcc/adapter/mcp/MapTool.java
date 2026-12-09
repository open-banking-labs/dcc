package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code map}: materialize a frozen entity version onto a facade carrier. */
@Component
public final class MapTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"entityCode":{"type":"string","description":"实体 code"},"entityVersion":{"type":"string","description":"冻结的实体版本"},"applicationCode":{"type":"string","description":"应用 code"},"targetKind":{"type":"string","description":"TABLE/API/MESSAGE"},"targetName":{"type":"string","description":"载体名称"},"dialect":{"type":"string","description":"TABLE 生成 DDL 的方言，默认 POSTGRESQL"},"fieldMappings":{"type":"array","items":{"type":"object"}},"omittedFields":{"type":"array","items":{"type":"object"}}},"required":["entityCode","entityVersion","applicationCode","targetKind","targetName","fieldMappings","omittedFields"]}
            """;

    private final MapUseCase map;
    private final McpProtocolMapper mapper;

    public MapTool(MapUseCase map, McpProtocolMapper mapper) {
        this.map = map;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "map";
    }

    @Override
    public String title() {
        return "物化映射";
    }

    @Override
    public String description() {
        return """
                什么时候用：实体版本定稿后，把它物化到表、接口或消息载体。
                什么时候不用：还没确定实体版本 → 先 apply；只想看定义 → describe。
                一个示例：{"entityCode":"customer","entityVersion":"1.2.0","applicationCode":"crm","targetKind":"TABLE","targetName":"customer","fieldMappings":[]}
                错误码：REQUIRED_FIELD_UNMAPPED、TARGET_DUPLICATE、TARGET_TYPE_NARROWED、MASKING_MISSING、FK_TARGET_MISSING。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.map(map.execute(mapper.mapCommand(
                DccToolSupport.requiredString(arguments, "entityCode"),
                DccToolSupport.requiredString(arguments, "entityVersion"),
                DccToolSupport.requiredString(arguments, "applicationCode"),
                DccToolSupport.requiredString(arguments, "targetKind"),
                DccToolSupport.requiredString(arguments, "targetName"),
                DccToolSupport.mappings(DccToolSupport.mapList(arguments, "fieldMappings")),
                DccToolSupport.omissions(DccToolSupport.mapList(arguments, "omittedFields")),
                DccToolSupport.optionalString(arguments, "dialect")))));
    }
}
