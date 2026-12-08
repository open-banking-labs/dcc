# 治理 · 行为规格

- 能力 ID：`006-governance`
- 状态：draft
- 关联契约：[domain-model](../../contracts/domain-model.md) · [error-codes](../../contracts/error-codes.md)

## 背景

破坏性变更目前只落一条 `ChangeRequest`，没有审批入口；质量规则也只是领域里的一个空壳。
这一片把治理闭环补上：审批、质量规则、审计。

## 范围

**做**：变更请求列表/批准/拒绝；质量规则 CRUD；规则在 `validate` 与 `generate` 时执行。

**不做**：多级审批、审批人委派、运行时数据校验。

## 场景

### S-01 待审批列表

```gherkin
GIVEN 存在一条 PENDING 的破坏性变更
WHEN GET /api/v1/change-requests?status=PENDING
THEN 返回该变更
AND 包含 targetCode 与 diff 摘要
```

### S-02 批准后落版本

```gherkin
GIVEN 一条删除字段的 PENDING 变更
WHEN POST /api/v1/change-requests/{id}/approve
THEN 实体产生新的 major 版本
AND 变更状态为 APPROVED
```

### S-03 拒绝后不变

```gherkin
GIVEN 一条 PENDING 变更
WHEN POST /api/v1/change-requests/{id}/reject
THEN 实体版本不变
AND 变更状态为 REJECTED
```

### S-04 质量规则阻断

```gherkin
GIVEN 实体 customer 的 mobile 长度 64
AND 存在一条 LENGTH<=32 的 ERROR 级规则
WHEN 生成 DDL
THEN 拒绝，错误码 VALIDATION_FAILED
AND 指出违反的规则
```

### S-05 质量规则 CRUD

```gherkin
WHEN POST /api/v1/quality-rules
THEN 201
AND GET 列表包含它
AND DELETE 后不再包含
```

## 完成定义

- `./mvnw -q test` 全绿。
- 审批动作写入审计（谁、何时、结论）。
- 规则求值集中在领域服务，REST/MCP 不各写一份。
