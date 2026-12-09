# 文档地图

## 给人看的

| 文档 | 回答什么 |
|---|---|
| [README](../README.md) | 这是什么、怎么跑 |
| [PLAN](PLAN.md) | 为什么要做、做到什么程度 |
| [architecture](architecture.md) | 系统怎么分层、模块怎么切 |
| [glossary](glossary.md) | 这些词是什么意思 |
| [STATUS](STATUS.md) | 现在有什么、还差什么 |
| [adr/](adr/) | 为什么这样决策 |

## 给 agent 看的

| 文档 | 用途 |
|---|---|
| [AGENTS.md](../AGENTS.md) | 入口、禁令、导航 |
| [constitution](constitution.md) | 不可协商原则（人也必读） |
| [contracts/](../contracts/) | 只读契约 |
| [specs/](../specs/) | 行为规格与任务 |
| [changes/](../changes/) | 提案 |

## 保鲜规则

- 每份文档头写 `状态 / 更新日期`。
- 死链、过期日期、ADR 取代关系由 `make docs` 检查。
- 历史文档进 `docs/archive/`，不删除。
- v1 文档已冻结在 [archive/v1](archive/v1/)，只作参考，不作依据。
