# DCC v2 · Data Contract Center

元数据平台。以元数据为唯一事实源，同时提供 Web 和 MCP 两种入口，
供人和编码 Agent 查询、校验、生成、追溯。

> 本仓库正在整体重写：`main` 是 v1（冻结），`v2` 是目标实现。
> 目标与范围见 [docs/PLAN.md](docs/PLAN.md)，设计见 [docs/architecture.md](docs/architecture.md)。

## 一句话

Agent 在写任何表结构或接口之前，默认先来这里查、校验；生成之后还能回来做漂移检测。

## 五层

```
概念 → 逻辑实体 → 物化映射 → 技术载体 → 治理
```

- 表和接口是派生物，不是源头。
- 版本只挂逻辑实体。
- 生成物只读，手改即漂移。

## 状态

可运行的第一版：领域内核、持久化、REST/MCP、生成器、控制台、治理端点已落地。
进度与缺口见 [docs/STATUS.md](docs/STATUS.md)。

## 文档

- [规划](docs/PLAN.md)
- [宪法](docs/constitution.md)
- [架构](docs/architecture.md)
- [术语](docs/glossary.md)
- [决策记录](docs/adr/)
- [Agent 入口](AGENTS.md)

## 技术栈

Java 17 · Spring Boot 4 · PostgreSQL · React + TypeScript
