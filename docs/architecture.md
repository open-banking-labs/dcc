# 架构

> 状态：v2 已实现，见 [STATUS](STATUS.md)
> 更新：2026-12-08
> 相关：[PLAN](PLAN.md) · [宪法](constitution.md) · [ADR-0001](adr/0001-five-layer-metadata-model.md)

## 0. 一句话

四个面，五层元数据，一个内核，两个入口，生成物只读。

## 1. 四个面

```mermaid
flowchart TB
  subgraph META[元数据面]
    L1["L1 业务概念"] --> L2["L2 逻辑实体"] --> L3["L3 物化映射"] --> L4["L4 技术载体"]
  end
  GOV["治理面<br/>血缘 · 质量 · 审批 · 审计"]
  PLAT["平台面<br/>租户 · 套餐 · 配额 · 计量 · 账单 · 运营台"]
  PROD["产物面<br/>生成 · 导出 · 漂移"]
  GOV -. 横切 .-> META
  PLAT -. 承载 .-> META
  META --> PROD
```

| 面 | 回答什么 | 主责 |
|---|---|---|
| 元数据面 | 系统怎么建 | L1–L4 |
| 治理面 | 建得对不对、谁批的 | L5 横切 |
| 产物面 | 怎么落到代码和库 | 生成、导出、漂移 |
| 平台面 | 谁能用、用多少、付多少 | 租户、套餐、计量、账单、运营台 |

规则：

- 平台面不进入 L1–L5 的领域模型，它是独立限界上下文。
- 治理面横切，不单独版本化。
- 产物面只读，纯派生。

## 2. 五层（元数据面）

| 层 | 谁写 | 可变性 |
|---|---|---|
| L1 | 人建、Agent 查 | 可增删改，被引用不可删 |
| L2 | 人建、Agent 建 | 版本化；兼容扩展自动，破坏性审批 |
| L3 | 人配、Agent 配 | 随 L2 版本冻结 |
| L4 | 无人直接写 | 纯派生，只读 |
| L5 | 人审批 | 横切 |

依赖方向严格单向下行：L2 只能引用 L1，L3 只能引用 L2 的某个版本，L4 只能由 L3 生成。

## 3. 模块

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
| `dcc-infra` | JPA 实体、仓储实现、搜索、对象存储 | domain |
| `dcc-adapter-web` | `/api` 与 `/api/admin` | app, client |
| `dcc-adapter-mcp` | MCP 原语 | app, client |
| `dcc-generator` | 模板渲染 | app |
| `dcc-bootstrap` | 装配 | 全部 |
| `dcc-security` | JWT、租户上下文、鉴权、配额校验 | client |

ArchUnit 规则（`make arch`）：

- `dcc-domain` 不得 import `org.springframework..`、`jakarta.persistence..`、`java.io..`
- adapter 不得 import `dcc-infra`
- app 不得 import adapter
- 上下文之间只能通过 `api` 包或领域事件

## 4. 包内上下文

```
dcc-domain/.../catalog       概念、字典项
dcc-domain/.../model         逻辑实体、字段
dcc-domain/.../materialize   物化映射
dcc-domain/.../artifact      载体（只读投影）
dcc-domain/.../governance    血缘、质量规则、审批、策略
dcc-domain/.../platform      租户、套餐、配额、计量、账单
```

每个上下文对外只暴露一个 `api` 包；跨上下文调用走它，不直接摸内部聚合。

## 5. 一次建设请求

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

## 6. 版本与审批

| 变更 | 判定 | 谁可以做 | 结果 |
|---|---|---|---|
| 改描述、改示例 | patch | Agent | 直接生效 |
| 加可选字段、加映射、加衍生 | compatible | Agent | 新 minor 版本 |
| 删字段、改类型、改主键、改语义 | breaking | 人 | 生成 ChangeRequest，批准后才落 |

版本号是 `major.minor.patch`，由字段级 diff 判定，不是手填。

## 7. 产物面：生成、导出、漂移

- **生成**：输入是 L2 某个版本 + L3 映射，输出 DDL、OpenAPI、DTO、校验类。
- **导出**：
  - API：单接口 / 应用级 OpenAPI 文档，JSON 与 YAML。
  - 表结构：单表 / 应用级 DDL，含全量与增量。
  - 清单：元数据清单 CSV / Excel，供离线评审。
- **标识**：每个产物带 `model@sha256`，可反查到实体版本。
- **漂移**：重算哈希 + 与真实库 / 代码比对，输出到表、列级别。
- 因为载体纯派生，漂移只有一种解释：有人绕过了平台。

## 8. 治理面：血缘与质量

**血缘**自动推导，不需要人工维护：

```
Concept → LogicalEntity → Materialization → PhysicalTable / ApiEndpoint → @MetaRef
```

- 正向：从一个概念查到它影响了哪些表、接口、代码。
- 反向：从一张表或一个接口查到它的上游实体与字段。
- 外部数据血缘采集（ETL / 任务级）为待定深度，见 [PLAN §6](PLAN.md)。

**质量规则**绑定到实体或字段：

- 规则类型：非空、枚举、正则、长度、精度、脱敏覆盖。
- 校验时机：生成前、漂移检查时。
- 运行时 SQL 校验为待定深度。

## 9. 平台面

| 能力 | 内容 | 归属 |
|---|---|---|
| 租户 | 组织、成员、角色 | `tenancy` |
| 套餐 | 功能开关、配额 | `platform` |
| 计量 | 调用量、实体数、生成次数 | `platform` |
| 账单 | 周期账单、用量明细 | `platform` |
| 运营台 | 租户、套餐、配额、账单、审计、公告 | `/api/admin` + 控制台运营区 |

两条规则：

- 计费与配额是横切能力，不进入 L1–L5 的领域模型。
- 运营台与租户台共用组件，但不共用权限模型：平台管理员不等于租户管理员。

## 10. 部署

- **一个 Spring Boot 应用**，暴露 `/api`、`/api/admin`、`/mcp` 三个入口。不拆多进程。
- PostgreSQL 存元数据与平台数据；Redis 只在确有会话 / 限流需求时引入。
- Docker 单镜像自托管，内部先用；SaaS 形态复用同一镜像。
- 控制台（租户台 + 运营台）是静态资源，由同一个应用托管。

## 11. 与 v1 的关系

| v1 的东西 | v2 怎么处理 |
|---|---|
| 四类 artifact 平铺 | 拆成五层，表 / 接口降为 L4 |
| 版本挂 artifact | 版本挂 L2 |
| 迁移工单、发布 JAR | 保留能力，按新模型重写 |
| `/cli/v1/*` 命令 API | 取消；CLI 改为 MCP 客户端 |
| Excel 导入导出 | 保留导出，作为产物面能力 |
| casebook、公告 | 公告并入运营台；casebook 不做 |
| 双进程部署 | 单应用多入口 |

## 12. 不做

- 以采集和检索为主的通用数据目录。
- 通用 BI / 报表引擎。
- 在代码仓库里存接口文档。
- v1 数据迁移。
- 事件溯源、重 CQRS、领域事件总线。
- 载体 override（见 [ADR-0002](adr/0002-artifacts-are-derived.md)）。
