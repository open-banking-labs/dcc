# 当前状态

> 更新：2026-12-09（目标范围内的能力已全部落地）
> 这份文件说“现在有什么、验证过什么、还差什么”。路线看不做数，看 [PLAN](PLAN.md)。

## 已验证可用

| 能力 | 状态 | 验证方式 |
|---|---|---|
| 五层领域模型（L1–L5） | 可用 | 领域测试；L4 artifact 已持久化 |
| 快照持久化 + 引用投影 | 可用 | H2 集成测试 |
| 用例层（search/validate/apply/map/describe） | 可用 | 用例测试 |
| 生成器（DDL/OpenAPI/DTO/校验类） | 可用 | 字节级确定性；方言走 SPI |
| 租户级导出 | 可用 | 接口文档 MD/HTML/DOCX、字典 XLSX、表结构 SQL（PG/MySQL/Oracle/TiDB/OceanBase）；异步任务 + 下载 |
| DDL 版本管理 | 可用 | V001/V002… 迁移脚本；ALTER 增删改字段；导出 zip |
| 分库分表/分区 | 可用 | 分片展开 N 表；PG/MySQL/Oracle 原生分区；主键/HASH 分区/缩容生成脚本或复核计划 |
| REST `/api/v1` | 可用 | 控制器测试 + 真实 HTTP 冒烟 |
| MCP `/mcp`（10 个工具 + 6 个 Resource 模板 + 2 个 Prompt） | 可用 | 真实 MCP 客户端握手与调用：tools/list、resources/templates/list、resources/read、prompts/list、prompts/get；未知 URI 返回 -32002 |
| 控制台（7 个页面） | 可用 | `npm run build` 通过 |
| 质量规则 CRUD 与求值 | 可用 | 真实 HTTP：规则阻断 DDL 生成 |
| 发布与变更审批 | 可用 | 真实 HTTP：publish → breaking → approve → 2.0.0 |
| 平台面（租户/套餐/计量/账单/配额/支付） | 可用 | 测试 + 配额阻断 + fake 支付 |
| Docker 打包 | 可用 | 首尔机镜像 + compose（Postgres），compose 默认 jwt |
| Go CLI | 可用 | 首尔机构建，对 18081 实例 map/generate 成功 |
| 鉴权 | 可用 | dev/jwt 双模式；默认 dev / 部署 jwt；审批端点仅 DCC_ADMIN；JWT 校验 iss/exp 与短密钥启动失败；13 个安全测试 |
| 漂移 / @MetaRef | 可用 | 元数据漂移（版本滞后 / 载体缺失 / 哈希不符） + 目标库表/列结构漂移 + 注解校验器 |
| E2E | 可用 | Playwright 5 用例通过（含 JWT） |
| CI | 已写 | GitHub Actions 四个 job，本机逐项复现 |

观测：/actuator/health、/actuator/prometheus、X-Trace-Id。

真实冒烟记录：

- 本机：概念 → 字典 → 实体 → 物化 → DDL 生成，REST 与 MCP 均通过；`usageCount` 与 `impact` 正确；发布 → 破坏性变更 → 审批 → 2.0.0。
- 本机 MCP：`meta://entity/{code}@{version}` 读取返回内联字典项的字段；`meta://table/{application}/{name}` 返回列、映射与 artifact 指纹；`generate-table`、`review-change` 可列举并取回。
- 首尔机（Docker + Postgres）：Go CLI 通过 MCP 完成 map 与 generate，artifact 落库可查；控制台首页 200。

## 已知缺口（不在本轮目标内）

1. **支付渠道**：账单模型可用，未接支付。

## 怎么跑

```bash
make gate                             # test + docs + console，唯一裁决入口
./scripts/remote-build.sh ./mvnw -q test   # 在首尔构建机跑测试
./mvnw -q test                      # 本机也能跑
./mvnw -q -DskipTests package       # 构建 jar
java -jar dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar  # 默认 dev
# 本地 dev 无需 token；postgres profile / docker compose 默认 jwt，
# 必须提供 DCC_SECURITY_JWT_SECRET（>=32 字节），详见 README「启动方式」。
# REST http://localhost:8080/api/v1
# MCP  http://localhost:8080/mcp
```

控制台：

```bash
export PATH="$HOME/.local/share/fnm/node-versions/v24.21.0/installation/bin:$PATH"
cd dcc-console && npm install && npm run dev
```
