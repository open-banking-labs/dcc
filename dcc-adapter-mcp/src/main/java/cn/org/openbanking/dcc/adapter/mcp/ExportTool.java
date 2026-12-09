package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.export.ExportUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code export}: create an asynchronous export job. */
@Component
public final class ExportTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"type":{"type":"string","description":"API_DOC/DICTIONARY/DDL"},"format":{"type":"string","description":"导出格式，DDL 只能是 SQL"},"applicationCode":{"type":"string","description":"可选应用 code，留空为整个租户"},"codes":{"type":"array","items":{"type":"string"},"description":"可选 code 列表，留空为整个租户"},"dialect":{"type":"string","description":"DDL 方言 code，来自 /exports/catalog"},"templateCode":{"type":"string","description":"可选模板 code，留空用类型默认模板"},"baseline":{"type":"boolean","description":"仅 DDL：是否包含 baseline 全量脚本"}},"required":["type","format","applicationCode","codes","dialect","templateCode","baseline"]}
            """;

    private final ExportUseCase exports;
    private final McpProtocolMapper mapper;

    public ExportTool(ExportUseCase exports, McpProtocolMapper mapper) {
        this.exports = exports;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "export";
    }

    @Override
    public String title() {
        return "导出";
    }

    @Override
    public String description() {
        return """
                什么时候用：要把字典、接口文档或 DDL 导出成文件时；创建后立即返回，渲染在后台进行。
                什么时候不用：只想看支持哪些类型/格式/方言 → GET /api/v1/exports/catalog；查已有任务 → export-status。
                一个示例：{"type":"DDL","format":"SQL","applicationCode":"crm","dialect":"MYSQL"}
                错误码：VALIDATION_FAILED。dialect 只用于 DDL，取值是 catalog 动态返回的 code，留空为 POSTGRESQL。
                baseline 只对 DDL 有效；true 时 zip 额外包含 V000__baseline.sql 全量脚本，默认 false。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.exportJob(exports.create(mapper.exportCommand(
                DccToolSupport.requiredString(arguments, "type"),
                DccToolSupport.requiredString(arguments, "format"),
                DccToolSupport.optionalString(arguments, "templateCode"),
                DccToolSupport.optionalString(arguments, "applicationCode"),
                DccToolSupport.stringList(arguments, "codes"),
                DccToolSupport.optionalString(arguments, "dialect"),
                DccToolSupport.optionalBoolean(arguments, "baseline")))));
    }
}
