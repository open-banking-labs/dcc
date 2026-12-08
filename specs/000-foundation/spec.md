# 领域内核 · 行为规格

- 能力 ID：`000-foundation`
- 状态：draft，待负责人评审
- 关联契约：[domain-model](../../contracts/domain-model.md) · [error-codes](../../contracts/error-codes.md)

## 背景

五层模型是整个产品的地基。这一片只做**纯领域层**：聚合、值对象、不变量、版本判定、引用检查。
不接持久化、不接 HTTP、不接 MCP。目的是让规则先于实现被固定下来，后面所有入口都复用它。

## 范围

**做**：

- L1 `Concept`、`DictionaryItem`
- L2 `LogicalEntity`、`LogicalField`
- L3 `Materialization`、`FieldMapping`
- 版本判定（compatible / breaking）
- 跨聚合引用检查
- ArchUnit 分层规则

**不做**（后续切片）：

- 持久化与 Flyway
- REST / MCP
- 生成器
- 控制台
- 平台面的计费与运营台

## 场景

### S-01 创建概念

```gherkin
GIVEN 租户内不存在 code 为 customer 的概念
WHEN 创建 Concept(customer)
THEN 创建成功，状态为 DRAFT
AND code 在租户内唯一
```

### S-02 别名冲突

```gherkin
GIVEN 概念 customer 的 aliases 包含 "客户"
WHEN 创建另一个概念，aliases 也包含 "客户"
THEN 拒绝，错误码 CODE_DUPLICATE
```

### S-03 字典项类型约束

```gherkin
GIVEN dataType = ENUM
WHEN enumValues 为空
THEN 拒绝，错误码 DICTIONARY_TYPE_INVALID

GIVEN dataType = STRING
WHEN 设置了 scale
THEN 拒绝，错误码 DICTIONARY_TYPE_INVALID
```

### S-04 字段约束不得放宽

```gherkin
GIVEN 字典项 phone.mobile 声明 length=32, required=true
WHEN 字段声明 length=64
THEN 拒绝，错误码 CONSTRAINT_LOOSER

WHEN 字段声明 required=false
THEN 拒绝，错误码 CONSTRAINT_LOOSER
```

### S-05 主键唯一

```gherkin
GIVEN 一个实体有两个 identity=true 的字段
WHEN 校验
THEN 拒绝，错误码 IDENTITY_AMBIGUOUS
```

### S-06 继承成环

```gherkin
GIVEN A extends B
WHEN 让 B extends A
THEN 拒绝，错误码 EXTENDS_CYCLE
```

### S-07 兼容扩展自动通过

```gherkin
GIVEN 实体 customer 已发布 1.1.0
WHEN 新增一个可选字段
THEN 判定为 COMPATIBLE
AND 新版本为 1.2.0
AND 不需要审批
```

### S-08 破坏性变更需要审批

```gherkin
GIVEN 实体 customer 已发布 1.1.0
WHEN 删除一个已发布字段
THEN 判定为 BREAKING
AND 生成 ChangeRequest
AND 不写入新版本
AND 返回 BREAKING_REQUIRES_APPROVAL
```

### S-09 被引用的字典项不可弃用

```gherkin
GIVEN 字典项 phone.mobile 被 customer.mobile 引用
WHEN 尝试弃用该字典项
THEN 拒绝，错误码 DICTIONARY_REFERENCED
AND 返回引用清单
```

### S-10 必填字段未映射

```gherkin
GIVEN 实体 customer 的 mobile 字段 required=true
WHEN 创建 Materialization 时既未映射 mobile，也未声明 omittedFields
THEN 拒绝，错误码 REQUIRED_FIELD_UNMAPPED
```

### S-11 敏感字段必须脱敏

```gherkin
GIVEN 字段 mobile 的 sensitivity = CONFIDENTIAL
WHEN 映射时 masking = NONE
THEN 拒绝，错误码 MASKING_MISSING
```

## 完成定义

- `./mvnw -pl dcc-domain test` 在干净树上通过。
- 每个场景至少一个测试，测试名引用场景编号。
- ArchUnit 分层规则通过。
- 不引入 Spring、JPA、HTTP 依赖到 `dcc-domain`。
