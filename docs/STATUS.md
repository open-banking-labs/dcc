# 当前状态

> 更新：2026-12-09
> 这份文件说“现在有什么、验证过什么、还差什么”。路线看不做数，看 [PLAN](PLAN.md)。

## 已验证可用

| 能力 | 状态 | 验证方式 |
|---|---|---|
| 五层领域模型（L1–L3 + 治理） | 可用 | 46 个领域测试 |
| 快照持久化 + 引用投影 | 可用 | H2 集成测试 |
| 用例层（search/validate/apply/map/describe） | 可用 | 用例测试 |
| 生成器（DDL/OpenAPI/DTO/校验类） | 可用 | 25 个测试，字节级确定性 |
| REST `/api/v1` | 可用 | 控制器测试 + 真实 HTTP 冒烟 |
| MCP `/mcp`（7 个工具） | 可用 | 真实 MCP 握手与 tools/call |
| 控制台（7 个页面） | 可用 | `npm run build` 通过 |
| 质量规则 CRUD | 可用 | 真实 HTTP 冒烟 |
| 变更审批（列表/批准/拒绝） | 端点可用 | 领域测试；缺少发布态实体，端到端未跑 |
| Docker 打包 | 已写 | 本机无 Docker，未构建镜像 |

真实冒烟记录：概念 → 字典 → 实体 → 物化 → DDL 生成，REST 与 MCP 均通过；
`usageCount` 与 `impact` 返回正确。

## 已知缺口

1. **发布动作缺失**：没有 `publish` 端点，实体停留在 DRAFT，破坏性变更的审批链路无法从 API 触发。
2. **规则求值未接入**：`RuleEvaluator` 已实现，但 `validate`/`generate` 还没有调用它。
3. **平台面未实现**：租户、套餐、配额、计量、账单、运营台只有规格。
4. **漂移未实现**：没有对真实库/代码的比对；`@MetaRef` 校验器也没有。
5. **Go CLI 未开始**：本机未安装 Go。
6. **控制台未接列表接口**：仍在用 search 汇总的临时方案。

## 怎么跑

```bash
./mvnw -q test                      # 全部测试
./mvnw -q -DskipTests package       # 构建 jar
java -jar dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar
# REST http://localhost:8080/api/v1
# MCP  http://localhost:8080/mcp
```

控制台：

```bash
export PATH="$HOME/.local/share/fnm/node-versions/v24.21.0/installation/bin:$PATH"
cd dcc-console && npm install && npm run dev
```
