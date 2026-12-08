# 用例层 · 行为规格

- 能力 ID：`002-app`
- 状态：draft
- 关联契约：[mcp-tools](../../contracts/mcp-tools.md) · [domain-model](../../contracts/domain-model.md)

## 背景

领域规则与持久化都已就位。这一片提供 Agent 建设闭环的第一段用例：
`search → validate → apply → map → describe`。REST 与 MCP 后续只做协议适配，不写业务逻辑。

## 范围

**做**：Search、Validate、Apply、Map、Describe 五个用例；事务边界；租户上下文；结构化错误。

**不做**：REST、MCP、生成器、漂移、影响分析、平台面。

## 场景

### S-01 复用检查

```gherkin
GIVEN 字典项 phone.mobile 被 3 个实体字段引用
WHEN search("手机号")
THEN 返回 phone.mobile
AND usageCount = 3
AND 结果按 score 降序
```

### S-02 校验不落库

```gherkin
GIVEN 一个有两个 identity 字段的实体定义
WHEN validate(ENTITY, payload)
THEN 返回 valid=false
AND violations 包含 IDENTITY_AMBIGUOUS
AND 数据库没有新增实体
```

### S-03 创建概念

```gherkin
GIVEN 租户内不存在 customer
WHEN apply(CONCEPT, customer, CREATE)
THEN 返回 status=DRAFT
AND 可以在 describe 中读到
```

### S-04 兼容扩展

```gherkin
GIVEN 实体 customer 已发布 1.1.0
WHEN apply(ENTITY, 新增可选字段, EXTEND)
THEN changeKind=COMPATIBLE
AND version=1.2.0
AND 已落库
```

### S-05 破坏性变更

```gherkin
GIVEN 实体 customer 已发布 1.1.0
WHEN apply(ENTITY, 删除字段, EXTEND)
THEN changeKind=BREAKING
AND 返回 changeRequestId
AND 实体版本仍为 1.1.0
```

### S-06 物化

```gherkin
GIVEN 实体 customer 1.2.0
WHEN map(customer, 1.2.0, crm, TABLE, customer)
THEN 返回 materializationId
AND 重复同目标映射返回 TARGET_DUPLICATE
```

### S-07 详情展开

```gherkin
GIVEN 实体 customer 的 mobile 引用 phone.mobile
WHEN describe(ENTITY, customer, 1.2.0)
THEN 返回字段中内联 phone.mobile 的 dataType 与约束
```

## 完成定义

- `./mvnw -q -pl dcc-app test` 通过。
- 用例不依赖 Spring MVC / MCP 类型。
- 每个用例一个入口类，方法签名使用命令对象。
- 失败一律抛 `DomainException` 子类，不返回 null。
