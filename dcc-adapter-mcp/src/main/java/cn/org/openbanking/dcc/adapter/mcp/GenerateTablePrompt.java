package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** MCP prompt {@code generate-table}: validate first, then map, then generate DDL. */
@Component
public final class GenerateTablePrompt implements DccPrompt {

    @Override
    public String name() {
        return "generate-table";
    }

    @Override
    public String title() {
        return "生成建表方案";
    }

    @Override
    public String description() {
        return """
                从实体与物化映射生成建表方案。要求先 describe/validate，再 map，最后 generate；
                不允许绕过映射手写 DDL，也不允许在校验失败时继续。
                """;
    }

    @Override
    public List<PromptArgument> arguments() {
        return List.of(
                DccPromptSupport.argument("entityCode", "实体 code", "要落表的实体，如 customer", true),
                DccPromptSupport.argument("entityVersion", "实体版本", "冻结的语义化版本，如 1.2.0", true),
                DccPromptSupport.argument("applicationCode", "应用 code", "目标应用，如 crm", true),
                DccPromptSupport.argument("targetName", "表名", "目标表名，如 customer", true),
                DccPromptSupport.argument("dialect", "方言", "DDL 方言 code；留空按 POSTGRESQL", false));
    }

    @Override
    public GetPromptResult get(Map<String, Object> arguments) {
        String entityCode = DccPromptSupport.required(arguments, "entityCode");
        String entityVersion = DccPromptSupport.required(arguments, "entityVersion");
        String applicationCode = DccPromptSupport.required(arguments, "applicationCode");
        String targetName = DccPromptSupport.required(arguments, "targetName");
        String dialect = DccPromptSupport.optional(arguments, "dialect", "POSTGRESQL");

        String text = """
                你是 DCC 平台的建表方案生成助手。目标：为实体 %s@%s 在应用 %s 生成表 %s 的建表方案（dialect: %s）。

                必须按顺序执行，不得跳步：
                1. 调用 describe（kind=ENTITY, code=%s, version=%s）读取实体与字段。逐个确认字段所引用字典项的
                   dataType、长度、精度、必填、pattern、枚举与敏感级别；字段约束只能比字典项更严，不能更宽。
                2. 先调用 validate（kind=ENTITY, payload=候选实体, baseVersion=%s）做自检。
                   如果本次还调整了字段映射，检查：必填/identity 字段不得遗漏；长度/精度/scale 不得收窄；
                   CONFIDENTIAL 字段必须设置 masking；nullable 不得放松必填；FK 目标必须存在。
                3. 仅当 validate 返回 valid=true 且映射满足上述约束时，才调用 map：
                   kind=TABLE, entityCode=%s, entityVersion=%s, applicationCode=%s, targetName=%s。
                4. map 成功后调用 generate（format=DDL, targetKind=TABLE）获得 SQL；生成失败时按错误码修正映射后重试，
                   不要手写或改写 DDL。
                5. 输出：表名、字段清单（物理列名、类型、可空、默认/掩码、来源字典项）、主键/索引/分区/分片说明、
                   被省略字段及原因，以及 generate 返回的 modelRef 与文件名。

                禁止：绕过 map 直接手写 DDL；validate 失败仍继续；忽略字典约束；对敏感字段省略 masking。
                错误码：REQUIRED_FIELD_UNMAPPED、TARGET_TYPE_NARROWED、MASKING_MISSING、FK_TARGET_MISSING、
                NOT_FOUND、VALIDATION_FAILED、GENERATION_FAILED。
                """.formatted(entityCode, entityVersion, applicationCode, targetName, dialect,
                entityCode, entityVersion, entityVersion, entityCode, entityVersion, applicationCode, targetName);

        return GetPromptResult.builder(List.of(PromptMessage.builder(Role.USER, new TextContent(text)).build()))
                .description("实体 + 映射 → 先校验再生成建表方案")
                .build();
    }
}
