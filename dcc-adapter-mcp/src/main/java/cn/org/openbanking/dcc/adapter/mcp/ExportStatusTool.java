package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.export.ExportUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/** MCP tool {@code export-status}: poll one export job. */
@Component
public final class ExportStatusTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"id":{"type":"string","description":"export 返回的任务 id"}},"required":["id"]}
            """;

    private final ExportUseCase exports;
    private final McpProtocolMapper mapper;

    public ExportStatusTool(ExportUseCase exports, McpProtocolMapper mapper) {
        this.exports = exports;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "export-status";
    }

    @Override
    public String title() {
        return "导出状态";
    }

    @Override
    public String description() {
        return """
                什么时候用：拿到 export 返回的 id 后轮询状态，成功时读取 fileName。
                什么时候不用：还没创建任务；要下载文件内容 → GET /api/v1/exports/{id}/file。
                一个示例：{"id":"5c1e..."}
                错误码：NOT_FOUND、VALIDATION_FAILED（id 非法）。status 为 PENDING/RUNNING/SUCCEEDED/FAILED。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.exportStatus(
                exports.get(UUID.fromString(DccToolSupport.requiredString(arguments, "id")))));
    }
}
