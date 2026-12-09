# ADR-0013：分库分表/分区是 L3 物化的属性

- 状态：已接受
- 日期：2026-12-09
- 决策者：项目负责人

## 背景

分库、分表、分区会影响物理表数量与 DDL，但它们是“怎么落地”的问题，不是业务实体本身的语义。

## 决策

- `TablePlacement` 挂在 `Materialization`（L3）上，包含：
  - `Sharding(databaseCount, tableCountPerDatabase, keyField, namePattern)`
  - `Partitioning(keyField, type=HASH/RANGE/LIST, count, interval, values)`
- 分库分表采用“按分片数生成 N 张物理表 DDL”。
- 分区按方言生成原生语法：
  - PG：`PARTITION BY` + 子分区 `CREATE TABLE ... PARTITION OF`
  - MySQL/TiDB/OceanBase：`PARTITION BY ... PARTITIONS n`
  - Oracle：`PARTITION BY HASH ... PARTITIONS n`
- 变更脚本：
  - 分片数增加 → 只 CREATE 新增表
  - RANGE 追加边界 → PG 建子分区 / MySQL ADD PARTITION
  - 分片数减少、HASH 分区数变化、分片键/命名模式/分区类型改变 → 明确要求人工迁移

## 理由

1. 同一个逻辑实体可以按不同应用/租户做不同分片，放在 L3 才不会污染 L2。
2. 分片与分区是物理落地，跟版本、字段语义无关。
3. 只对可安全自动化的变更生成脚本，其余交给人，避免生成错误 DDL。

## 代价与缓解

| 代价 | 缓解 |
|---|---|
| 复杂重分布不能自动完成 | 明确报错，给出“需人工迁移” |
| 各方言分区语法差异大 | `SqlDialect` 提供分区子句方法，不支持则报错 |
| 控制台表单更复杂 | 默认关闭，折叠区域，未启用时提交 null |

## 被否决的方案

- **放在 L2 逻辑实体上**：同一实体无法在不同应用采用不同分片。
- **只记录元数据、不生成 DDL**：租户仍需手工写分片/分区 SQL。
