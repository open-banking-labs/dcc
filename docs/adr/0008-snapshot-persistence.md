# ADR-0008：版本用快照存储，查询用投影表

- 状态：已接受
- 日期：2026-12-08
- 决策者：项目负责人

## 背景

`LogicalEntity` 每次变更产生一个新版本，版本由字段级 diff 判定，并携带内容哈希。
存储上有两条路：

1. 完全规范化：实体表、字段表、版本表、字段版本表。
2. 快照：身份表 + 版本表，版本体存 JSON 文本，另建投影表供查询。Postgres 的 jsonb 作为后续优化，不阻塞首版。

## 决策

采用**快照 + 投影**：

- 身份表：`logical_entity`（id、code、concept、created_at）。
- 版本表：`logical_entity_version`（entity_id、version、content text、content_hash、status、created_by、message）。
- 投影表：`entity_field_projection`（entity_id、version、field_code、dictionary_code、required、sensitivity），供搜索与影响分析。
- `Concept`、`DictionaryItem` 是可变聚合，直接存当前态；引用关系进 `reference` 表。

## 理由

1. 领域已经用规范化 JSON 计算哈希；快照与哈希天然一致，审计也简单。
2. 版本是只读的，规范化多版本会带来大量连接和迁移复杂度。
3. 影响分析与复用检查只关心少数几个字段，投影表足够。
4. 迁移、回滚、导出都可以直接读一个版本的完整快照。

## 代价与缓解

| 代价 | 缓解 |
|---|---|
| JSON 文本不能直接建索引 | 需要的字段进投影表；投影由同一次事务更新；后续可迁 jsonb |
| 投影与快照可能不一致 | 提供 `verify` 用例重算；漂移检查覆盖投影 |
| JSON 结构演进需要兼容 | 快照带 `schemaVersion`；读取时按版本反序列化 |

## 被否决的方案

- **完全规范化**：多版本 × 多字段 × 多引用，表数量与连接成本过高，且与“版本即快照”的心智模型不符。
- **事件溯源**：需要重放与投影重建，和“同步校验、立即生成”的交互冲突。
