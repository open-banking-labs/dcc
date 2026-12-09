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

## 从 clean clone 到 UI

```bash
git clone <仓库地址> dcc && cd dcc
./scripts/build-console.sh        # npm install + npm run build，dist 拷入 dcc-bootstrap 静态资源
./mvnw -q -DskipTests package     # 构建后端 jar
java -jar dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar
# 打开 http://localhost:8080/
```

默认 `dcc.security.mode=dev`：无需 token，固定默认租户；部署时切 `jwt`（见下）。

## 启动方式

### 本地 dev

`application.yml` 默认 `dcc.security.mode=dev`：全部请求放行，使用固定默认租户，无需 token。

```bash
make run
# 或 ./mvnw -q -pl dcc-bootstrap spring-boot:run
# REST http://localhost:8080/api/v1
# MCP  http://localhost:8080/mcp
```

审批端点在 dev 模式下不校验角色，操作人记为 `dev`，仅适合本地演示。

### 部署 jwt

`application-postgres.yml` 默认 `dcc.security.mode=jwt`，密钥必须至少 32 字节，否则启动失败。
token 必须带 `exp`、`sub`（作为操作人）、`tenant_id`（UUID）、`roles`；配置 `DCC_SECURITY_JWT_ISSUER`
后还会校验 `iss`。审批（`/api/v1/change-requests/*/approve|reject`）要求 `DCC_ADMIN`。

```bash
DCC_SECURITY_JWT_SECRET='至少 32 字节的 HS256 密钥' docker compose up -d --build
# 可选：DCC_SECURITY_JWT_ISSUER=<issuer>、DCC_SECURITY_JWT_TENANT_CLAIM=<claim>

# 直接运行 jar（postgres profile 同样默认 jwt）：
SPRING_PROFILES_ACTIVE=postgres \
DCC_SECURITY_JWT_SECRET='至少 32 字节的 HS256 密钥' \
java -jar dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar

# 本地想用容器跑无鉴权演示，必须显式指定 dev：
DCC_SECURITY_MODE=dev DCC_SECURITY_JWT_SECRET='0123456789abcdef0123456789abcdef' \
docker compose up -d --build
```

测试与本地默认配置不变：仍用 `application.yml` 的 dev 模式。

## 文档

- [规划](docs/PLAN.md)
- [宪法](docs/constitution.md)
- [架构](docs/architecture.md)
- [术语](docs/glossary.md)
- [决策记录](docs/adr/)
- [Agent 入口](AGENTS.md)

## 技术栈

Java 17 · Spring Boot 4 · PostgreSQL · React + TypeScript
