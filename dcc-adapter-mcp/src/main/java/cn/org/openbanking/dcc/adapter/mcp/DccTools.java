package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.client.FieldMappingRequest;
import cn.org.openbanking.dcc.client.DriftRequest;
import cn.org.openbanking.dcc.client.OmittedFieldRequest;
import cn.org.openbanking.dcc.client.ToolError;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** One tool per Agent decision point. Every tool delegates to the same dcc-app use case as REST. */
@Component
public final class DccTools {

    private final SearchUseCase search;
    private final DescribeUseCase describe;
    private final ValidateUseCase validate;
    private final ApplyUseCase apply;
    private final MapUseCase map;
    private final GenerateUseCase generate;
    private final ImpactUseCase impact;
    private final DriftUseCase drift;
    private final ExportUseCase exports;
    private final McpProtocolMapper mapper;

    public DccTools(SearchUseCase search, DescribeUseCase describe, ValidateUseCase validate, ApplyUseCase apply,
                    MapUseCase map, GenerateUseCase generate, ImpactUseCase impact, DriftUseCase drift,
                    ExportUseCase exports, McpProtocolMapper mapper) {
        this.search = search;
        this.describe = describe;
        this.validate = validate;
        this.apply = apply;
        this.map = map;
        this.generate = generate;
        this.impact = impact;
        this.drift = drift;
        this.exports = exports;
        this.mapper = mapper;
    }

    @McpTool(name = "search", description = """
            什么时候用：准备新建概念、字段、字典项、实体、表或接口之前，先查有没有可复用的定义。
            什么时候不用：已知 code 要看完整定义 → describe；要算影响面 → impact。
            一个示例：{"query":"客户手机号","kinds":["DICTIONARY"],"limit":10}
            错误码：VALIDATION_FAILED。usageCount 是真实引用条数，是复用决策的主要依据。
            """)
    public Object search(@McpToolParam(description = "自然语言查询，如「客户手机号」", required = true) String query,
                         @McpToolParam(description = "可选类型 CONCEPT/DICTIONARY/ENTITY；留空查全部") List<String> kinds,
                         @McpToolParam(description = "最多返回条数，默认 10") Integer limit) {
        return call(() -> mapper.search(search.execute(new SearchUseCase.Command(query, kinds,
                limit == null ? 10 : limit))));
    }

    @McpTool(name = "describe", description = """
            什么时候用：拿到 code 后看完整定义，或读取实体的某个具体版本。
            什么时候不用：只知道自然语言描述 → 先 search；要判断谁在引用 → impact。
            一个示例：{"kind":"ENTITY","code":"customer","version":"1.2.0"}
            错误码：NOT_FOUND、VALIDATION_FAILED。返回的 references 已内联字典项的 code、dataType 与约束。
            """)
    public Object describe(@McpToolParam(description = "类型 CONCEPT/DICTIONARY/ENTITY", required = true) String kind,
                           @McpToolParam(description = "语义化 code，如 customer", required = true) String code,
                           @McpToolParam(description = "可选实体版本，如 1.2.0") String version) {
        return call(() -> mapper.describe(describe.execute(new DescribeUseCase.Command(mapper.kind(kind), code,
                version))));
    }

    @McpTool(name = "validate", description = """
            什么时候用：提交前自检，或预判一次变更是不是破坏性的；不落库、无副作用。
            什么时候不用：已经确定要写入 → apply（它内部会校验）。
            一个示例：{"kind":"ENTITY","payload":{"code":"customer","fields":[]},"baseVersion":"1.1.0"}
            错误码：VALIDATION_FAILED。违反领域不变量时返回 valid=false 与 violations，不抛异常。
            """)
    public Object validate(@McpToolParam(description = "类型 CONCEPT/DICTIONARY/ENTITY", required = true) String kind,
                           @McpToolParam(description = "定义载荷对象", required = true) Map<String, Object> payload,
                           @McpToolParam(description = "可选基线版本") String baseVersion) {
        return call(() -> mapper.validate(validate.execute(mapper.validateCommand(kind, payload, baseVersion))));
    }

    @McpTool(name = "apply", description = """
            什么时候用：确认要创建或扩展元数据时写入。
            什么时候不用：只想检查 → validate；只要看定义 → describe。
            一个示例：{"kind":"ENTITY","payload":{"code":"customer","conceptCode":"customer","fields":[]},"mode":"CREATE","message":"feat(customer): add entity"}
            错误码：CODE_DUPLICATE、CONSTRAINT_LOOSER、EXTENDS_CYCLE、BREAKING_REQUIRES_APPROVAL。
            message 必填且用 commit 风格；BREAKING 只返回 changeRequestId，不写新版本。
            """)
    public Object apply(@McpToolParam(description = "类型 CONCEPT/DICTIONARY/ENTITY", required = true) String kind,
                        @McpToolParam(description = "定义载荷对象", required = true) Map<String, Object> payload,
                        @McpToolParam(description = "CREATE 或 EXTEND，默认 CREATE") String mode,
                        @McpToolParam(description = "commit 风格的变更说明，必填", required = true) String message) {
        return call(() -> mapper.apply(apply.execute(mapper.applyCommand(kind, payload, mode, message))));
    }

    @McpTool(name = "map", description = """
            什么时候用：实体版本定稿后，把它物化到表、接口或消息载体。
            什么时候不用：还没确定实体版本 → 先 apply；只想看定义 → describe。
            一个示例：{"entityCode":"customer","entityVersion":"1.2.0","applicationCode":"crm","targetKind":"TABLE","targetName":"customer","fieldMappings":[]}
            错误码：REQUIRED_FIELD_UNMAPPED、TARGET_DUPLICATE、TARGET_TYPE_NARROWED、MASKING_MISSING、FK_TARGET_MISSING。
            """)
    public Object map(@McpToolParam(description = "实体 code", required = true) String entityCode,
                      @McpToolParam(description = "冻结的实体版本", required = true) String entityVersion,
                      @McpToolParam(description = "应用 code", required = true) String applicationCode,
                      @McpToolParam(description = "TABLE/API/MESSAGE", required = true) String targetKind,
                      @McpToolParam(description = "载体名称", required = true) String targetName,
                      List<java.util.Map<String, Object>> fieldMappings,
                      List<java.util.Map<String, Object>> omittedFields) {
        return call(() -> mapper.map(map.execute(mapper.mapCommand(entityCode, entityVersion, applicationCode,
                targetKind, targetName, mappings(fieldMappings), omissions(omittedFields)))));
    }

    private static List<FieldMappingRequest> mappings(List<java.util.Map<String, Object>> raw) {
        if (raw == null) {
            return List.of();
        }
        List<FieldMappingRequest> out = new java.util.ArrayList<>();
        for (java.util.Map<String, Object> item : raw) {
            out.add(new FieldMappingRequest(text(item, "fieldCode"), text(item, "targetField"),
                    number(item, "length"), number(item, "precision"), number(item, "scale"),
                    text(item, "masking"), bool(item, "nullable")));
        }
        return out;
    }

    private static List<OmittedFieldRequest> omissions(List<java.util.Map<String, Object>> raw) {
        if (raw == null) {
            return List.of();
        }
        List<OmittedFieldRequest> out = new java.util.ArrayList<>();
        for (java.util.Map<String, Object> item : raw) {
            out.add(new OmittedFieldRequest(text(item, "fieldCode"), text(item, "reason")));
        }
        return out;
    }

    private static String text(java.util.Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static Integer number(java.util.Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value instanceof Number n ? n.intValue() : value == null ? null : Integer.valueOf(String.valueOf(value));
    }

    private static Boolean bool(java.util.Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value instanceof Boolean b ? b : value == null ? null : Boolean.valueOf(String.valueOf(value));
    }

    @McpTool(name = "generate", description = """
            什么时候用：需要一个可落库、可交付的派生产物时。
            什么时候不用：只想看定义 → describe；还没做物化映射 → map。
            一个示例：{"entityCode":"customer","entityVersion":"1.2.0","applicationCode":"crm","targetKind":"TABLE","targetName":"customer","format":"DDL"}
            错误码：NOT_FOUND、GENERATION_FAILED。format ∈ DDL/OPENAPI/DTO/VALIDATION。
            """)
    public Object generate(@McpToolParam(description = "实体 code", required = true) String entityCode,
                           @McpToolParam(description = "冻结的实体版本", required = true) String entityVersion,
                           @McpToolParam(description = "应用 code", required = true) String applicationCode,
                           @McpToolParam(description = "TABLE/API/MESSAGE", required = true) String targetKind,
                           @McpToolParam(description = "载体名称", required = true) String targetName,
                           @McpToolParam(description = "DDL/OPENAPI/DTO/VALIDATION", required = true) String format) {
        return call(() -> mapper.generate(generate.execute(mapper.generateCommand(entityCode, entityVersion,
                applicationCode, targetKind, targetName, format))));
    }

    @McpTool(name = "impact", description = """
            什么时候用：准备改或弃用一个定义之前，先看真实引用面。
            什么时候不用：刚建好且确定没人引用；只想看自身定义 → describe。
            一个示例：{"kind":"DICTIONARY","code":"phone.mobile","change":"DEPRECATE"}
            错误码：NOT_FOUND。total 与 impacts 条数一致，impacts 给出引用方的 kind、code、字段与严重级别。
            """)
    public Object impact(@McpToolParam(description = "CONCEPT/DICTIONARY/ENTITY", required = true) String kind,
                         @McpToolParam(description = "目标 code", required = true) String code,
                         @McpToolParam(description = "计划变更，如 DEPRECATE/DELETE", required = true) String change) {
        return call(() -> mapper.impact(impact.execute(mapper.impactCommand(kind, code, change))));
    }

    @McpTool(name = "drift", description = """
            什么时候用：已经 map 过并知道 applicationCode，怀疑实体版本过时、载体行缺失或哈希被手改，做只读检查。
            什么时候不用：还没生成映射 → 先 map；需要真实数据库结构或代码差异比对 → 本工具不做，仅检查元数据侧三种规则。
            一个示例：{"applicationCode":"crm"}
            错误码：VALIDATION_FAILED（applicationCode 为空或不合法）。无漂移返回 findings: []；findings 的 kind 为 OUTDATED_VERSION / MISSING_ARTIFACT / HASH_MISMATCH，severity 为 ERROR。
            """)
    public Object drift(@McpToolParam(description = "应用 code，如 crm", required = true) String applicationCode) {
        return call(() -> mapper.drift(drift.execute(mapper.driftCommand(new DriftRequest(applicationCode)))));
    }

    @McpTool(name = "export", description = """
            什么时候用：要把字典、接口文档或 DDL 导出成文件时；创建后立即返回，渲染在后台进行。
            什么时候不用：只想看支持哪些类型/格式/方言 → GET /api/v1/exports/catalog；查已有任务 → export-status。
            一个示例：{"type":"DDL","format":"SQL","applicationCode":"crm","dialect":"MYSQL"}
            错误码：VALIDATION_FAILED。dialect 只用于 DDL，取值是 catalog 动态返回的 code，留空为 POSTGRESQL。
            baseline 只对 DDL 有效；true 时 zip 额外包含 V000__baseline.sql 全量脚本，默认 false。
            """)
    public Object export(@McpToolParam(description = "API_DOC/DICTIONARY/DDL", required = true) String type,
                         @McpToolParam(description = "导出格式，DDL 只能是 SQL", required = true) String format,
                         @McpToolParam(description = "可选应用 code，留空为整个租户") String applicationCode,
                         @McpToolParam(description = "可选 code 列表，留空为整个租户") List<String> codes,
                         @McpToolParam(description = "DDL 方言 code，来自 /exports/catalog") String dialect,
                         @McpToolParam(description = "可选模板 code，留空用类型默认模板") String templateCode,
                         @McpToolParam(description = "仅 DDL：是否包含 baseline 全量脚本") Boolean baseline) {
        return call(() -> mapper.exportJob(exports.create(mapper.exportCommand(type, format, templateCode,
                applicationCode, codes, dialect, baseline))));
    }

    @McpTool(name = "export-status", description = """
            什么时候用：拿到 export 返回的 id 后轮询状态，成功时读取 fileName。
            什么时候不用：还没创建任务；要下载文件内容 → GET /api/v1/exports/{id}/file。
            一个示例：{"id":"5c1e..."}
            错误码：NOT_FOUND、VALIDATION_FAILED（id 非法）。status 为 PENDING/RUNNING/SUCCEEDED/FAILED。
            """)
    public Object exportStatus(@McpToolParam(description = "export 返回的任务 id", required = true) String id) {
        return call(() -> mapper.exportStatus(exports.get(UUID.fromString(id))));
    }

    private static Object call(Supplier<Object> action) {
        try {
            return action.get();
        } catch (DomainException error) {
            return new ToolError(error.code(), error.getMessage(), error.details());
        } catch (IllegalArgumentException error) {
            return new ToolError("VALIDATION_FAILED", error.getMessage(),
                    Map.of("message", error.getMessage() == null ? "" : error.getMessage()));
        }
    }
}
