# AGENTS.md

DCC v2 —— Agent 优先的元数据平台。**进场先读本文件。**

## 读什么

1. 本文件
2. [docs/constitution.md](docs/constitution.md) —— 不可协商原则
3. [docs/architecture.md](docs/architecture.md) —— 五层与模块边界
4. 目标目录最近的 `AGENTS.md`
5. `specs/<id>/spec.md` 与 `tasks.md`

README、PLAN 是给人看的，不给 Agent 当规则。

## 只读区（不得修改）

- `contracts/**`
- `docs/adr/**`
- `docs/constitution.md`
- `specs/**/spec.md` 的「场景」与「完成定义」
- `changes/**`（只能新增提案）

## 全局禁令

1. 不得为实现改契约；缺契约写 `changes/` 提案。
2. 不得手改生成物（L4 载体）；表、接口、DDL、OpenAPI 只能由映射生成。
3. REST 与 MCP 必须共用 `dcc-app` 的同一用例，禁止各写一套查询或写入。
4. `dcc-domain` 不得依赖 Spring、JPA 或任何 IO。
5. 不得跨层 import；adapter 不得依赖 infra；domain 不依赖任何模块。
6. 破坏性变更不得由 Agent 自动执行，必须走审批。
7. 不得声称“测试通过”，以 `make gate` 的 exit code 为准。
8. 一次任务一个场景集；单次新增 > 300 行退回重拆。
9. 不得自主扩范围；新需求写进 TODO。
10. 不得把字段描述复制进代码或 markdown；代码只放 `@MetaRef`。

## 命令

```bash
make gate    # 唯一裁决入口：test + arch + docs + console
make test    # 单测（./mvnw -q test）
make docs    # Markdown 死链检查
make console # 控制台构建（cd dcc-console && npm run build）
make arch    # ArchUnit 分层规则（dcc-bootstrap，*ArchitectureTest，全模块 classpath）
make e2e     # JWT 模式 Playwright 端到端（scripts/e2e-jwt.sh）
make build   # 跳过测试打包
make run     # 本地起应用（/api + /mcp，默认 dev）
```

## 导航

| 要改什么 | 去哪 |
|---|---|
| 五层模型与不变量 | `dcc-domain/` |
| 用例 | `dcc-app/` |
| 持久化 | `dcc-infra/` |
| REST | `dcc-adapter-web/` |
| MCP | `dcc-adapter-mcp/` |
| 生成模板 | `dcc-generator/` |
| 领域契约 | `contracts/domain-model.md` |
| MCP 契约 | `contracts/mcp-tools.md` |
| 行为规格 | `specs/` |
