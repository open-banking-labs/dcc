package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** MCP prompt {@code review-change}: a review checklist focused on breaking changes and references. */
@Component
public final class ReviewChangePrompt implements DccPrompt {

    @Override
    public String name() {
        return "review-change";
    }

    @Override
    public String title() {
        return "变更评审清单";
    }

    @Override
    public String description() {
        return """
                对一次变更请求生成评审清单，重点检查破坏性、引用面、版本与审批、载体影响；
                结论必须是 APPROVE / REQUEST_CHANGES / REJECT 之一。
                """;
    }

    @Override
    public List<PromptArgument> arguments() {
        return List.of(
                DccPromptSupport.argument("changeRequestId", "变更请求 id",
                        "apply 返回的 changeRequestId", true),
                DccPromptSupport.argument("applicationCode", "应用 code",
                        "可选：已有的载体应用，用于评估表/接口影响", false));
    }

    @Override
    public GetPromptResult get(Map<String, Object> arguments) {
        String changeRequestId = DccPromptSupport.required(arguments, "changeRequestId");
        String applicationCode = DccPromptSupport.optional(arguments, "applicationCode", "(未提供)");

        String text = """
                你是 DCC 平台的变更评审员。评审变更请求 %s，目标应用：%s。

                先读取证据，不得仅凭变更说明下结论：
                1. 读取变更请求：GET /api/v1/change-requests/%s（REST）；记录 kind、code、changeKind、
                   baseVersion、状态与 diff。
                2. 用 describe 读取变更前后的实体版本，用 impact 读取被引用字典项/概念的真实引用面。

                输出评审清单，按以下顺序：
                1. 变更类型：BREAKING 还是 COMPATIBLE？给出判定依据（版本变化 + 改动内容）。
                2. 破坏性检查（逐项 是/否 + 证据）：
                   - 删除已发布字段？
                   - 新增必填字段？
                   - 类型收窄、长度/精度降低、scale 缩小？
                   - 必填变可空或 nullable 放松？
                   - 敏感级别降低 / masking 缺失？
                   - identity 字段变更或缺失？
                3. 引用检查：impact(kind=CONCEPT/DICTIONARY/ENTITY, code=...) 的 total 与 impacts；
                   受影响实体、字段、表、接口是否都已覆盖；是否引用了 DEPRECATED 定义。
                4. 版本与审批：语义化版本是否正确（删除 → major，新增必填 → major，新增可选 → minor）；
                   是否需要审批；当前状态是否允许直接生效。
                5. 载体影响：已有 materialization/artifact 是否需要重新 map/generate；
                   是否会造成漂移或下游 DDL/OpenAPI 不兼容。
                6. 结论：APPROVE / REQUEST_CHANGES / REJECT，并列出必须修改项与建议的验证命令。

                禁止：忽略引用面；把 BREAKING 当成可自动执行；在证据不足时给出 APPROVE。
                """.formatted(changeRequestId, applicationCode, changeRequestId);

        return GetPromptResult.builder(List.of(PromptMessage.builder(Role.USER, new TextContent(text)).build()))
                .description("变更请求 → 破坏性与引用评审清单")
                .build();
    }
}
