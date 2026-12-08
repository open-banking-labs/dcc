# DCC v2 · 诉求梳理与落地计划

> 状态：规划中，目标态已定，代码未开始
> 更新：2026-12-08
> **本文是诉求与路线，不是当前状态。** 当前状态看 [README](../README.md)，设计看 [architecture](architecture.md)。

## 0. 一页速览

| 维度 | 结论 |
|---|---|
| 产品 | 元数据平台。不是数据目录，不存业务数据 |
| 核心命题 | 元数据是唯一事实源；表和接口是它的派生物 |
| 入口 | Web（人）+ MCP（Agent 与 CLI），共用同一套用例 |
| 领域模型 | 五层：概念 → 逻辑实体 → 物化映射 → 技术载体 → 治理 |
| 版本 | 只挂逻辑实体；兼容扩展自动，破坏性变更审批 |
| 生成物 | 纯派生，只读；手改即漂移 |
| 首批用户 | 内部团队 |
| 交付 | 整体重写，不迁移 v1，不分批上线 |
| 技术栈 | Java 17 · Spring Boot 4 · PostgreSQL · React + TypeScript |
| 客户端 | Go CLI（MCP 客户端，低优先级） |

## 1. 三份对话各自给了什么

| 来源 | 给了什么 | 采纳 |
|---|---|---|
| 豆包（Spring AI MCP） | MCP 四原语、`@MetaRef`、五层元数据 | 原语模型、锚点、五层 |
| DeepSeek ①（银行 Spec） | L0 全局 / L1 领域 / L2 功能的规格方法；不变量必须可判定 | 宪法与不变量写法 |
| DeepSeek ②（定位与分发） | Agent 的 ground truth、Resource 引用展开、建设闭环、分发三阶段 | 双面同源、8 个工具、分发路线 |

## 2. 产品定义

一句话：**让 Agent 在写任何表结构或接口之前，默认先来这里查、校验；生成之后还能回来做漂移检测。**

三条推论：

1. 必须能被 Agent 调用，不只是被人打开 —— MCP 是一等入口。
2. 必须能说“不” —— 校验、审批、漂移阻断。
3. 必须能追溯 —— 每个生成物都能回到某个实体版本。

## 3. 五层模型

| 层 | 聚合 / 实体 | 关键不变量 | 版本 |
|---|---|---|---|
| L1 业务概念 | `Concept`、`DictionaryItem` | 同租户 code 唯一；被引用不可删；别名唯一 | 无版本，只有状态 |
| L2 逻辑实体 | `LogicalEntity` + `LogicalField` | 字段必须引用字典项或基础类型；extends 无环；破坏性变更必须 major | 版本挂这里 |
| L3 物化映射 | `Materialization` + `FieldMapping` | 必需字段必须映射或有 `omitReason`；类型不得窄化；外键目标必须存在 | 随 L2 版本冻结 |
| L4 技术载体 | `PhysicalTable`、`ApiEndpoint`、`MessageSchema` | 只能由映射生成；手改即漂移 | 派生物，带 `model@sha256` |
| L5 治理 | Owner、Policy、Lineage、ChangeRequest、Audit | 破坏性变更走审批；敏感字段必须有脱敏策略 | 横切，不单独版本化 |

四条规则：

1. `DataStandard` 不消失，降为 L1 的字典项，L2 字段引用它。
2. 表结构和接口定义降为 L4 派生物。这是与 v1 最大的语义差别。
3. 版本只挂 L2；L3 是投影，L4 是渲染结果。
4. 对外标识用 code，不用数字 id。

## 4. 两个入口，一个内核

Web 和 MCP 不是两套系统，是同一个 app 层的两个 adapter。

Agent 的建设闭环：

```
search → validate → apply → map → generate → impact → drift
```

外加 `describe` 作为详情补充。

Resource 三条规则：引用展开、粒度分级、单条体积上限。

## 5. 客户端

| 客户端 | 协议 | 优先级 |
|---|---|---|
| Web 控制台 | REST | 与后端同步重做 |
| Go CLI | MCP | 低，MCP 面稳定后接入 |

CLI 是 MCP 客户端，复用同一套工具契约，**不另开 `/cli/v1/*` 命令 API**。CI 需要批量操作时走 REST。

## 6. 不做什么

- 不做数据目录、数据血缘采集、数据质量执行。
- 不做通用 BI / 报表。
- 不做“代码仓库里存接口文档”的方案。
- 不做多租户 SaaS 的计费与运营后台。
- 不做 v1 数据迁移。

## 7. 关键决策

| # | 决策 | 结论 | 记录 |
|---|---|---|---|
| 1 | 元数据分层 | 五层，不缩水 | [ADR-0001](adr/0001-five-layer-metadata-model.md) |
| 2 | 载体是否可改 | 纯派生，只读 | [ADR-0002](adr/0002-artifacts-are-derived.md) |
| 3 | v1 怎么办 | 整体重写，不迁移 | [ADR-0003](adr/0003-rewrite-not-migrate.md) |
| 4 | Java 分层 | COLA 5 + DDD 战术 + 阿里手册 | [ADR-0004](adr/0004-cola5-ddd.md) |
| 5 | 双面关系 | 同一 app 层，两个 adapter | [ADR-0005](adr/0005-one-core-two-adapters.md) |
| 6 | 控制台 | 与后端同步重做 | 本文 |
| 7 | Go CLI | 保留，MCP 客户端，低优先级 | 本文 |
| 8 | 首批用户 | 内部团队 | 本文 |

## 8. 施工顺序

不分批上线，但施工有依赖顺序；每一步都按最终形态实现。

1. 领域内核：五层实体、不变量、版本规则，纯 Java
2. 持久化：JPA 映射 + Flyway 干净 baseline
3. 应用用例：校验、物化、影响分析、发布、迁移
4. REST
5. MCP：Resource / Tool / Prompt / Complete
6. 生成器：DDL、OpenAPI、DTO、校验类
7. 控制台：按五层信息架构
8. 治理：审批、审计、策略、血缘
9. `@MetaRef` + 构建期校验
10. Go CLI：MCP 客户端
11. 打包：Docker 自托管

## 9. 整体验收

- [ ] Agent 通过 MCP 从零建实体、映射到表、生成 DDL、查影响面，全程不打开控制台
- [ ] 同一份元数据，REST 与 MCP 返回一致
- [ ] 手改数据库后，漂移检查能定位到具体表 / 列
- [ ] 破坏性变更被拒绝，并返回引用清单
- [ ] 代码里只有 `@MetaRef`，没有重复的字段描述
- [ ] `make gate` 在干净树上通过

## 10. 修订记录

| 日期 | 变更 |
|---|---|
| 2026-12-08 | 初稿：五层、纯派生、整体重写、控制台同步、CLI 保留但降级 |
