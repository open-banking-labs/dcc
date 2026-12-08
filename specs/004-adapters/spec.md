# 双入口 · 行为规格

- 能力 ID：`004-adapters`
- 状态：draft
- 关联契约：[mcp-tools](../../contracts/mcp-tools.md) · [error-codes](../../contracts/error-codes.md)

## 背景

用例层已经能完成 `search → validate → apply → map → describe`。这一片把它暴露为 REST 与 MCP，
并证明两个入口行为一致。

## 范围

**做**：REST 控制器、MCP 工具、统一错误映射、入口一致性契约测试、可启动的 Spring Boot 应用。

**不做**：鉴权细化、控制台、漂移执行、平台面。

## 场景

### S-01 REST 创建

```gherkin
WHEN POST /api/v1/concepts 创建 customer
THEN 201
AND Location 指向 /api/v1/concepts/customer
AND 响应体包含 status=DRAFT
```

### S-02 REST 冲突

```gherkin
GIVEN customer 已存在
WHEN 再次 POST
THEN 409
AND 错误码 CODE_DUPLICATE
```

### S-03 校验结果

```gherkin
WHEN POST /api/v1/entities/validate 提交非法定义
THEN 200
AND body.valid = false
AND violations 非空
```

### S-04 入口一致

```gherkin
GIVEN 同一个 search 请求
WHEN 分别走 REST 与 MCP
THEN 两者的 code/name/usageCount 完全一致
```

### S-05 MCP 破坏性变更

```gherkin
GIVEN 实体已发布
WHEN 通过 MCP apply 删除字段
THEN 返回 changeRequestId
AND 实体版本不变
```

### S-06 未知类型

```gherkin
WHEN GET /api/v1/search?kinds=UNKNOWN
THEN 400
AND 错误码 VALIDATION_FAILED
```

## 完成定义

- `./mvnw -q test` 全绿。
- REST 与 MCP 都只调用 `dcc-app` 的用例。
- 错误统一映射为 `{code, message, details, traceId}`。
- 应用可以 `./mvnw -pl dcc-bootstrap spring-boot:run` 启动（H2 或 PostgreSQL）。
