# 生成器 · 行为规格

- 能力 ID：`003-generator`
- 状态：draft
- 关联契约：[domain-model](../../contracts/domain-model.md) · [PLAN](../../docs/PLAN.md)

## 背景

产物面把 L2 版本 + L3 映射渲染成可落库、可交付的文件。生成必须确定性：同样的输入，
字节级相同，才能用哈希做漂移检测。

## 范围

**做**：DDL、OpenAPI、DTO、校验类四种产物；类型映射；`model@sha256` 头；导出接口。

**不做**：执行 DDL、推送到网关、运行时校验。

## 场景

### S-01 生成建表 DDL

```gherkin
GIVEN 实体 customer 1.2.0 映射到表 crm.customer
WHEN 生成 DDL
THEN 包含 CREATE TABLE "crm"."customer"
AND 每列类型由字典项类型映射得到
AND 首行注释包含 model@sha256
```

### S-02 主键与索引

```gherkin
GIVEN identity 字段 id，以及映射声明的主键
WHEN 生成 DDL
THEN 包含 PRIMARY KEY
AND 列顺序与字段顺序一致
```

### S-03 生成 OpenAPI

```gherkin
GIVEN 实体 customer 映射为 API GET /customers/{id}
WHEN 生成 OpenAPI
THEN 输出合法 JSON
AND paths 包含该路径
AND schema 字段引用字典项的约束
```

### S-04 生成 DTO

```gherkin
GIVEN 实体 customer 1.2.0
WHEN 生成 DTO
THEN 输出 Java record
AND 字段类型按映射表转换
```

### S-05 确定性

```gherkin
GIVEN 同一份输入
WHEN 生成两次
THEN 两次输出字节相同
AND sha256 相同
```

### S-06 类型映射

```gherkin
GIVEN dataType=DECIMAL precision=18 scale=2
WHEN 生成 DDL
THEN 列类型为 numeric(18,2)
```

## 完成定义

- `./mvnw -q -pl dcc-generator test` 通过。
- 生成器不依赖 infra / web / mcp。
- 模板外置在 `src/main/resources/templates`，可用测试固定样例。
