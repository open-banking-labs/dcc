# 领域模型契约

> 状态：v2 草案，待评审
> 更新：2026-12-08
> 本文件是 L1–L5 的唯一事实源。实现与本文冲突时，改实现；本文有缺口时，写 `changes/` 提案。

## 0. 约定

| 约定 | 规则 |
|---|---|
| 标识 | 每个聚合有不可变 `id`（UUID）与人类可读 `code`；对外只暴露 `code` |
| code 格式 | 小写，点分，`[a-z][a-z0-9_.]{1,63}`，租户内唯一 |
| 租户 | 所有业务行带 `tenant_id`；跨租户不可见 |
| 状态 | `DRAFT → ACTIVE → DEPRECATED`；`DEPRECATED` 仍可被解析，不能再被新引用 |
| 删除 | 物理删除仅限从未发布且无引用的记录；其余一律弃用 |
| 版本 | 只有 `LogicalEntity` 有 `major.minor.patch`，其余实体不带版本 |
| 金额 / 时间 | 不涉及；时间一律 `Instant`，UTC |

## 1. L1 业务概念

### 1.1 Concept（术语）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | UUID | 是 | |
| `code` | string | 是 | 租户内唯一，如 `customer` |
| `name` | string | 是 | 显示名 |
| `definition` | text | 是 | 一句话定义，不超过 500 字 |
| `aliases` | string[] | 否 | 别名，用于复用检查 |
| `domainCode` | string | 否 | 业务域 |
| `owner` | string | 是 | 负责人 subject |
| `sensitivity` | enum | 是 | `PUBLIC` / `INTERNAL` / `CONFIDENTIAL` |
| `status` | enum | 是 | `DRAFT` / `ACTIVE` / `DEPRECATED` |

不变量：

- `code` 租户内唯一。
- `aliases` 在全部 Concept 中不重复（大小写不敏感），避免同一别名指向两个概念。
- 存在引用它的 `LogicalEntity` 时，`status` 不能改为 `DEPRECATED`，也不能删除，返回引用清单。

### 1.2 DictionaryItem（字典项）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | UUID | 是 | |
| `code` | string | 是 | 如 `phone.mobile` |
| `name` | string | 是 | |
| `dataType` | enum | 是 | `STRING` / `INTEGER` / `LONG` / `DECIMAL` / `BOOLEAN` / `DATE` / `DATETIME` / `ENUM` / `UUID` / `JSON` |
| `length` | int | 否 | 仅 `STRING` |
| `precision` | int | 否 | 仅 `DECIMAL` |
| `scale` | int | 否 | 仅 `DECIMAL`，≤ precision |
| `required` | boolean | 是 | 默认是否必填 |
| `pattern` | string | 否 | 正则 |
| `enumValues` | object[] | 否 | 仅 `ENUM`，每项 `{code, label}` |
| `sensitivity` | enum | 是 | 同 Concept |
| `status` | enum | 是 | |

不变量：

- `code` 租户内唯一。
- `ENUM` 必须有非空 `enumValues`；非 `ENUM` 不得有。
- `length` 只能用于 `STRING`；`precision/scale` 只能用于 `DECIMAL`。
- 存在引用它的 `LogicalField` 时不可删除；`DEPRECATED` 后新字段不得再引用。
- `DRAFT` 可以被引用（草稿态建图）；发布是治理动作，不阻断建设闭环。

## 2. L2 逻辑实体

### 2.1 LogicalEntity（聚合根）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | UUID | 是 | 聚合根 id，跨版本不变 |
| `code` | string | 是 | 租户内唯一 |
| `name` | string | 是 | |
| `conceptCode` | string | 是 | 引用 L1 Concept |
| `description` | text | 否 | |
| `version` | semver | 是 | 当前版本 |
| `status` | enum | 是 | `DRAFT` / `ACTIVE` / `DEPRECATED` |
| `extendsCode` | string | 否 | 父实体 code，同租户 |
| `fields` | LogicalField[] | 是 | 至少一个 |
| `contentHash` | string | 是 | 规范化后的 SHA-256 |

不变量：

- `code` 租户内唯一；`conceptCode` 必须存在且为 `ACTIVE`。
- `extendsCode` 必须存在、已发布，且继承链无环。
- 字段 `code` 在实体内唯一。
- 必须恰好有一个字段标记为 `identity`。
- 已发布版本的字段 `code` 不可重命名；要改就新建字段并弃用旧字段（major）。
- 任何破坏性变更（删字段、改类型、改必填性、改主键、改语义）必须走 `ChangeRequest`。

### 2.2 LogicalField（值对象）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string | 是 | 实体内唯一 |
| `name` | string | 是 | |
| `dictionaryCode` | string | 二选一 | 引用 L1 DictionaryItem |
| `inlineType` | enum | 二选一 | 仅用于衍生字段，取值同 `dataType` |
| `required` | boolean | 是 | 可以比字典项更严，不能更松 |
| `length` | int | 否 | 可收窄，不可放宽 |
| `precision` / `scale` | int | 否 | 可收窄，不可放宽 |
| `derivedExpression` | string | 否 | 衍生字段表达式；与 `dictionaryCode` 二选一 |
| `identity` | boolean | 是 | 是否主键 |
| `sensitivity` | enum | 是 | 不得低于所引用字典项的级别 |
| `description` | text | 否 | |

不变量：

- `dictionaryCode` 与 `inlineType` 恰好一个非空。
- 约束只能收紧：`required false→true` 允许，`true→false` 拒绝；`length` 只能变小；`scale` 只能变大（更精确）。
- `length`/`precision`/`scale` 为空表示继承字典项约束，不视为放宽；显式给值时才比较。
- `sensitivity` 不得低于字典项。
- `identity=true` 的字段必须 `required=true`，且不参与 `derivedExpression`。

## 3. L3 物化映射

### 3.1 Materialization（聚合根）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | UUID | 是 | |
| `entityCode` | string | 是 | |
| `entityVersion` | semver | 是 | 冻结的实体版本 |
| `applicationCode` | string | 是 | 落点应用 |
| `targetKind` | enum | 是 | `TABLE` / `API` / `MESSAGE` |
| `targetName` | string | 是 | 表名 / 接口 code / 主题名 |
| `fieldMappings` | FieldMapping[] | 是 | |
| `omittedFields` | object[] | 否 | `{fieldCode, reason}` |
| `placement` | TablePlacement | 否 | 分片/分区；为空表示单个物理表 |
| `dialectCode` | string | 是 | 生成 DDL 的 SQL 方言；缺省 `POSTGRESQL`，随快照 JSON 持久化 |

不变量：

- `(applicationCode, targetKind, targetName)` 唯一。
- 实体所有 `required=true` 的字段，必须被映射，或出现在 `omittedFields` 且带原因。
- `identity` 字段必须映射。
- 引用的 `entityCode@entityVersion` 必须存在且未弃用（`DRAFT` 可映射）。
- 外键目标必须存在于同一应用的同环境载体中。
- 同一载体的迁移脚本必须使用该载体的 `dialectCode`；DDL 导出 job 的方言必须与导出范围内所有脚本和物化一致，否则 `VALIDATION_FAILED` 并在 `details.mismatches` 列出 target 与方言。
- 升级请求未提供 `placement` 或 `dialectCode` 时继承旧载体；显式移除 placement 不支持，按人工迁移处理。

### 3.2 FieldMapping（值对象）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `fieldCode` | string | 是 | 引用 LogicalField |
| `targetField` | string | 是 | 列名 / 接口字段名 |
| `length` / `precision` / `scale` | int | 否 | 目标侧约束，只能放宽，不能收紧 |
| `masking` | enum | 否 | `NONE` / `PARTIAL` / `FULL` / `HASH` |
| `nullable` | boolean | 否 | 默认跟随字段 `required` |

不变量：

- `targetField` 在同一载体中唯一。
- 目标约束不得比实体字段更窄：`length` 只能 ≥，`precision` 只能 ≥，`scale` 只能 ≥（目标要能容纳字段的全部小数位）。
- 敏感字段必须配置非 `NONE` 的 `masking`，否则校验失败。
- `required=true` 的字段，`nullable` 必须为 `false`。

### 3.3 TablePlacement（可选值对象）

| 字段 | 类型 | 说明 |
|---|---|---|
| `Sharding.databaseCount` / `tableCountPerDatabase` | int | 均 ≥1；按索引生成 `databaseCount × tableCountPerDatabase` 张物理表 |
| `Sharding.keyField` | string | 必须存在于实体字段且已映射 |
| `Sharding.namePattern` | string | 默认 `{base}_{db}_{table}`，支持 `{base}` / `{db}` / `{table}` |
| `Partitioning.keyField` | string | 同上；按方言生成原生分区 |
| `Partitioning.type` | enum | `HASH` / `RANGE` / `LIST` |
| `Partitioning.count` / `interval` / `values` | int / string / string[] | HASH 需 `count`，RANGE 需 `interval`，LIST 需 `values` |

不变量：

- 无分片时物理表名等于 `targetName`；有分片时按 `namePattern` 展开，数据库名为 `<schema>_<db>`。
- 首次物化生成全部分片/分区；分片数只增不减，新增时只生成新增物理表。
- HASH 分区数变化、key/pattern 变化、RANGE 边界改写与 LIST 值变化均需人工迁移，返回 `VALIDATION_FAILED`。
- 数据库漂移检查必须按 `placement.physicalTables(...)` 逐张物理表校验，不能只检查逻辑 `targetName`。

## 4. L4 技术载体

载体由 L3 生成，**没有任何写接口**。字段只读，写操作一律返回 `ARTIFACT_READ_ONLY`。

### 4.1 PhysicalTable

| 字段 | 说明 |
|---|---|
| `schema` / `name` | 物理定位 |
| `columns` | 列名、类型、长度、精度、可空、注释 |
| `primaryKey` | 列名列表 |
| `indexes` | 索引名、列、唯一性 |
| `shardKey` | 可选 |
| `contentHash` | `model@sha256:…` |

### 4.2 ApiEndpoint

| 字段 | 说明 |
|---|---|
| `method` / `path` | 如 `POST /accounts` |
| `requestSchema` / `responseSchema` | 由映射字段派生 |
| `statusCodes` | 成功与错误码 |
| `contentHash` | |

### 4.3 MessageSchema

| 字段 | 说明 |
|---|---|
| `topic` | |
| `payloadSchema` | |
| `contentHash` | |

## 5. L5 治理

### 5.1 QualityRule

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | UUID | |
| `scope` | enum | `ENTITY` / `FIELD` / `TABLE` / `API` |
| `targetCode` | string | 目标 code |
| `type` | enum | `NOT_NULL` / `ENUM` / `PATTERN` / `LENGTH` / `RANGE` / `MASK_COVERAGE` |
| `severity` | enum | `ERROR` / `WARN` |
| `expression` | string | 规则参数 |

校验时机：`validate`、`generate`、`drift`。`ERROR` 级阻断。

### 5.2 ChangeRequest

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | UUID | |
| `targetType` | enum | `ENTITY` / `MATERIALIZATION` |
| `targetCode` | string | |
| `changeKind` | enum | `BREAKING` |
| `diff` | json | 字段级 diff |
| `status` | enum | `PENDING` / `APPROVED` / `REJECTED` |
| `requestedBy` / `decidedBy` | string | |

### 5.3 Lineage

不落库为独立聚合，按引用关系实时推导：

```
Concept ← LogicalEntity → Materialization → Artifact → @MetaRef
```

## 6. 平台面（最小）

| 实体 | 关键字段 | 说明 |
|---|---|---|
| `Tenant` | code, name, status, planCode | 组织 |
| `Plan` | code, limits, features | 套餐 |
| `MeteringRecord` | tenantId, metric, quantity, period | 用量 |
| `Invoice` | tenantId, period, lines, total, status | 账单 |

规则：

- 配额校验在用例入口，由 `dcc-security` 的配额拦截器执行。
- 平台面不引用 L1–L5 的聚合。

## 7. 跨层规则

1. 引用只能向下：L4 → L3 → L2 → L1。
2. 弃用是软删除：被引用的对象只能 `DEPRECATED`，不能物理删除。
3. 任何 `breaking` 变更先生成 `ChangeRequest`，批准后才写入新版本。
4. 生成物带 `model@sha256`，必须能反查到 `entityCode@version`。
5. 错误码见 [error-codes](error-codes.md)。
