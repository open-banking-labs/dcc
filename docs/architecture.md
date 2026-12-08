# 架构

> 状态：目标架构，代码未开始
> 更新：2026-12-08
> 相关：[PLAN](PLAN.md) · [宪法](constitution.md) · [ADR-0001](adr/0001-five-layer-metadata-model.md)

## 0. 一句话

五层元数据，一个内核，两个入口，生成物只读。

## 1. 五层

```mermaid
flowchart TB
  L1["L1 业务概念<br/>Concept · DictionaryItem"]
  L2["L2 逻辑实体<br/>LogicalEntity · LogicalField"]
  L3["L3 物化映射<br/>Materialization · FieldMapping"]
  L4["L4 技术载体<br/>PhysicalTable · ApiEndpoint"]
  L5["L5 治理<br/>Owner · Policy · Lineage · Approval"]
  L1 --> L2 --> L3 --> L4
  L5 -. 横切 .- L1
  L5 -. 横切 .- L2
  L5 -. 横切 .- L3
  L5 -. 横切 .- L4
```

| 层 | 谁写 | 可变性 |
|---|---|---|
| L1 | 人建、Agent 查 | 可增删改，被引用不可删 |
| L2 | 人建、Agent 建 | 版本化；兼容扩展自动，破坏性审批 |
| L3 | 人配、Agent 配 | 随 L2 版本冻结 |
| L4 | 无人直接写 | 纯派生，只读 |
| L5 | 人审批 | 横切 |

依赖方向严格单向下行：L2 只能引用 L1，L3 只能引用 L2 的某个版本，L4 只能由 L3 生成。

## 2. 模块

按 COLA 5 的依赖方向切，另加 `client`（对外 DTO）和 `generator`（生成端口实现）。

```mermaid
flowchart LR
  web[dcc-adapter-web] --> app[dcc-app]
  mcp[dcc-adapter-mcp] --> app
  app --> domain[dcc-domain]
  infra[dcc-infra] --> domain
  gen[dcc-generator] --> app
  boot[dcc-bootstrap] -. 装配 .-> web
  boot -. 装配 .-> mcp
  sec[dcc-security] -. 横切 .-> web
  sec -. 横切 .-> mcp
```

| 模块 | 放什么 | 允许依赖 |
|---|---|---|
| `dcc-domain` | 聚合、值对象、领域服务、仓储接口 | 无 |
| `dcc-app` | 用例、事务边界、端口 | domain |
| `dcc-client` | 对外 DTO | 无 |
| `dcc-infra` | JPA 实体、仓储实现、搜索 | domain |
| `dcc-adapter-web` | REST | app, client |
| `dcc-adapter-mcp` | MCP 原语 | app, client |
| `dcc-generator` | 模板渲染 | app |
| `dcc-bootstrap` | 装配 | 全部 |
| `dcc-security` | JWT、租户上下文、鉴权 | client |

ArchUnit 规则（`make arch`）：

- `dcc-domain` 不得 import `org.springframework..`、`jakarta.persistence..`、`java.io..`
- adapter 不得 import `dcc-infra`
- app 不得 import adapter
- 上下文之间只能通过 `api` 包或领域事件

## 3. 包内上下文

```
dcc-domain/.../catalog       概念、字典项
dcc-domain/.../model         逻辑实体、字段
dcc-domain/.../materialize   物化映射
dcc-domain/.../artifact      载体（只读投影）
dcc-domain/.../governance    审批、策略、血缘
```

每个上下文对外只暴露一个 `api` 包；跨上下文调用走它，不直接摸内部聚合。

## 4. 一次建设请求

```mermaid
sequenceDiagram
  participant A as Agent
  participant M as MCP
  participant U as App
  participant D as Domain
  participant G as Generator
  A->>M: search("客户手机号")
  M->>U: SearchUseCase
  U->>D: 查概念 / 字典项
  D-->>M: 候选 + 被引用次数
  M-->>A: 结构化候选
  A->>M: apply(新实体)
  M->>U: ApplyUseCase
  U->>D: 校验不变量
  D-->>A: 通过 / 结构化错误
  A->>M: map(entity → table)
  A->>M: generate(ddl)
  M->>G: 渲染
  G-->>A: DDL + model@sha256
```

## 5. 版本与审批

| 变更 | 判定 | 谁可以做 | 结果 |
|---|---|---|---|
| 改描述、改示例 | patch | Agent | 直接生效 |
| 加可选字段、加映射、加衍生 | compatible | Agent | 新 minor 版本 |
| 删字段、改类型、改主键、改语义 | breaking | 人 | 生成 ChangeRequest，批准后才落 |

版本号是 `major.minor.patch`，由字段级 diff 判定，不是手填。

## 6. 生成与漂移

- 输入：L2 某个版本 + L3 映射。
- 产物：DDL、OpenAPI、DTO、校验类。
- 每个产物带 `model@sha256` 头，可反查到实体版本。
- 漂移检查：重算哈希 + 与真实库 / 代码比对，输出到表、列级别。
- 因为载体纯派生，漂移只有一种解释：有人绕过了平台。

## 7. 部署

- **一个 Spring Boot 应用**，暴露 `/api` 与 `/mcp` 两个入口。不再拆两个进程。
- PostgreSQL 存元数据；Redis 只在确有会话 / 限流需求时引入。
- Docker 单镜像自托管，内部先用。
- 控制台是静态资源，由同一个应用托管。

## 8. 与 v1 的关系

| v1 的东西 | v2 怎么处理 |
|---|---|
| 四类 artifact 平铺 | 拆成五层，表 / 接口降为 L4 |
| 版本挂 artifact | 版本挂 L2 |
| 迁移工单、发布 JAR | 保留能力，按新模型重写 |
| `/cli/v1/*` 命令 API | 取消；CLI 改为 MCP 客户端 |
| Excel 导入导出、casebook、公告 | 不做 |
| 双进程部署 | 单应用双入口 |

## 9. 不做

- 事件溯源、重 CQRS、领域事件总线。
- 数据目录、血缘采集、质量执行。
- 多租户 SaaS 运营后台。
- 载体 override（见 [ADR-0002](adr/0002-artifacts-are-derived.md)）。
