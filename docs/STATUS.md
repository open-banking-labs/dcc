# 当前状态

> 更新：2026-12-09（发布与规则求值已打通）
> 这份文件说“现在有什么、验证过什么、还差什么”。路线看不做数，看 [PLAN](PLAN.md)。

## 已验证可用

| 能力 | 状态 | 验证方式 |
|---|---|---|
| 五层领域模型（L1–L5） | 可用 | 领域测试；L4 artifact 已持久化 |
| 快照持久化 + 引用投影 | 可用 | H2 集成测试 |
| 用例层（search/validate/apply/map/describe） | 可用 | 用例测试 |
| 生成器（DDL/OpenAPI/DTO/校验类） | 可用 | 25 个测试，字节级确定性 |
| REST `/api/v1` | 可用 | 控制器测试 + 真实 HTTP 冒烟 |
| MCP `/mcp`（7 个工具） | 可用 | 真实 MCP 握手与 tools/call |
| 控制台（7 个页面） | 可用 | `npm run build` 通过 |
| 质量规则 CRUD 与求值 | 可用 | 真实 HTTP：规则阻断 DDL 生成 |
| 发布与变更审批 | 可用 | 真实 HTTP：publish → breaking → approve → 2.0.0 |
| 平台面（租户/套餐/计量/账单/配额） | 可用 | 本地测试 + 配额阻断 |
| Docker 打包 | 可用 | 首尔机镜像 + compose（Postgres） |
| Go CLI | 可用 | 首尔机构建，对 18081 实例 search 成功 |

真实冒烟记录：概念 → 字典 → 实体 → 物化 → DDL 生成，REST 与 MCP 均通过；
`usageCount` 与 `impact` 返回正确。

## 已知缺口

1. **配额未阻断**：平台有套餐与配额字段，但创建实体时还没有强制检查。
2. **运营台未做**：Admin API 已有，控制台没有运营页面。
3. **漂移未实现**：没有对真实库/代码的比对；`@MetaRef` 校验器也没有。
4. **Go CLI 待补命令**：只覆盖基础工具，缺少配置与错误提示打磨。
5. **控制台未接列表接口**：仍在用 search 汇总的临时方案。
6. **控制台未覆盖治理**：质量规则与审批只有 REST，没有页面。

## 怎么跑

```bash
./scripts/remote-build.sh ./mvnw -q test   # 在首尔构建机跑测试
./mvnw -q test                      # 本机也能跑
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
