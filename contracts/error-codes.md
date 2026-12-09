# 错误码契约

> 状态：v2 草案
> 更新：2026-12-08

所有错误返回统一结构：

```json
{
  "code": "DICTIONARY_REFERENCED",
  "message": "字典项 phone.mobile 仍被 3 个字段引用",
  "details": { "references": [{ "kind": "ENTITY", "code": "customer", "field": "mobile" }] },
  "traceId": "..."
}
```

`code` 稳定，`message` 可读，`details.references` 供 Agent 自行恢复。

## 通用

| code | HTTP | 语义 | Agent 恢复方式 |
|---|---|---|---|
| `VALIDATION_FAILED` | 400 | 入参不合法 | 按 `details.violations` 逐项修 |
| `NOT_FOUND` | 404 | 目标不存在 | 用 `search` 找正确 code |
| `CODE_DUPLICATE` | 409 | code 冲突 | 换 code 或复用已有对象 |
| `CONFLICT` | 409 | 并发写冲突 | 重新读取后重试 |
| `UNAUTHORIZED` | 401 | 未认证 | 停止，提示配置 token |
| `FORBIDDEN` | 403 | 无权限 | 停止，提示申请权限 |
| `TENANT_INACTIVE` | 403 | 租户停用 | 停止 |
| `QUOTA_EXCEEDED` | 429 | 超出租户配额 | 停止，提示升级套餐 |
| `RATE_LIMITED` | 429 | 触发限流 | 退避后重试 |
| `INTERNAL_ERROR` | 500 | 未预期内部错误 | 停止，不要重试；带 traceId 报告 |

## 领域

| code | HTTP | 语义 | Agent 恢复方式 |
|---|---|---|---|
| `CONCEPT_REFERENCED` | 409 | 概念被实体引用，不能弃用/删除 | 先改引用方，或放弃该操作 |
| `DICTIONARY_REFERENCED` | 409 | 字典项被字段引用 | 同上 |
| `DICTIONARY_TYPE_INVALID` | 422 | 类型与约束不匹配（如 STRING 带 scale） | 按 `dataType` 修正 |
| `FIELD_DICTIONARY_MISSING` | 422 | 字段既无字典项也无内联类型 | 补 `dictionaryCode` 或 `inlineType` |
| `CONSTRAINT_LOOSER` | 422 | 字段/映射约束比上游更松 | 收紧到上游范围内 |
| `SENSITIVITY_LOWERED` | 422 | 敏感级别低于上游 | 抬高敏感级别 |
| `MASKING_MISSING` | 422 | 敏感字段未配置脱敏 | 设置 `masking` |
| `EXTENDS_CYCLE` | 422 | 实体继承成环 | 断开环 |
| `IDENTITY_AMBIGUOUS` | 422 | 主键字段不是恰好一个 | 指定唯一 `identity` |
| `FIELD_CODE_IMMUTABLE` | 422 | 已发布字段被重命名/删除 | 新建字段并弃用旧字段 |
| `IDENTITY_FIELD_INVALID` | 422 | 主键字段为空或为衍生字段 | 修正主键字段 |
| `FIELD_TYPE_AMBIGUOUS` | 422 | 字段类型来源不明确 | 字典项与内联类型二选一 |
| `BREAKING_REQUIRES_APPROVAL` | 409 | 破坏性变更未走审批 | 生成 `ChangeRequest`，等待批准 |
| `APPROVAL_PENDING` | 409 | 审批未完成 | 轮询或停止 |
| `REQUIRED_FIELD_UNMAPPED` | 422 | 必填字段未映射且未声明省略 | 补映射或 `omittedFields` |
| `TARGET_DUPLICATE` | 409 | 物化目标重复 | 换 `targetName` |
| `TARGET_TYPE_NARROWED` | 422 | 目标载体类型窄于实体字段 | 放宽目标类型 |
| `FK_TARGET_MISSING` | 422 | 外键目标不存在 | 先建目标表 |
| `ARTIFACT_READ_ONLY` | 405 | 试图直接写 L4 载体 | 改 L2/L3 后重新生成 |
| `DRIFT_DETECTED` | 409 | 实际库/代码与元数据不一致 | 读 `details.findings`，回平台修正 |
| `GENERATION_FAILED` | 500 | 生成器内部失败 | 重试一次；仍失败则报告 |

## 规则

- 新增错误码必须同时更新本文件与 `contracts/mcp-tools.md` 中对应工具的错误列表。
- 不允许用 `VALIDATION_FAILED` 兜底领域错误；领域错误必须有自己的码。
