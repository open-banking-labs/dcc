# 决策记录

> 状态：v2
> 更新：2026-12-10

每篇 ADR 记录一个不可逆或跨模块的决定：背景、决策、理由、代价、被否决的方案。
被推翻的 ADR 标 `superseded by NNNN`，不删除。

| 编号 | 标题 | 状态 |
|---|---|---|
| [0001](0001-five-layer-metadata-model.md) | 元数据分五层 | 已接受 |
| [0002](0002-artifacts-are-derived.md) | 载体纯派生，不允许 override | 已接受 |
| [0003](0003-rewrite-not-migrate.md) | 整体重写，不迁移 v1 | 已接受 |
| [0004](0004-cola5-ddd.md) | 分层用 COLA 5，建模用 DDD 战术 | 已接受 |
| [0005](0005-one-core-two-adapters.md) | 一个内核，两个 adapter | 已接受 |
| [0006](0006-cli-as-mcp-client.md) | CLI 是 MCP 客户端，不另开命令 API | 已接受 |
| [0007](0007-platform-plane.md) | 平台面独立于元数据面 | 已接受 |
| [0008](0008-snapshot-persistence.md) | 版本用快照存储，查询用投影表 | 已接受 |
| [0009](0009-draft-can-be-referenced.md) | 草稿态可被引用，发布是治理动作 | 已接受 |
| [0010](0010-auth-model.md) | 默认 dev、可选 JWT 的鉴权模型 | 已接受 |
| [0011](0011-dialect-spi.md) | 数据方言用 SPI 注册，不用枚举 + switch | 已接受 |
| [0012](0012-ddl-migration-history.md) | DDL 按变更保存为迁移脚本历史 | 已接受 |
| [0013](0013-table-placement.md) | 分库分表/分区是 L3 物化的属性 | 已接受 |
| [0014](0014-api-versioning.md) | API 版本策略 | 已接受 |

## 什么时候写

- 影响模块边界、数据模型、协议、部署形态的决定。
- 有明确替代方案、且以后可能有人问“为什么不用另一种”的决定。
- 不写：命名、目录、单个类的实现选择。
