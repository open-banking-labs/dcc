# 平台面 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | `Tenant`、`Plan`、`MeteringRecord`、`Invoice` 聚合 | S-01..S-05 | domain | `dcc-domain/src/main/java/**/platform/**` | `./mvnw -q -pl dcc-domain test` |
| T-02 | V3 迁移：plan、metering_record、invoice、invoice_line | S-01..S-05 | infra | `dcc-infra/src/main/resources/db/migration/**` | `./mvnw -q -pl dcc-infra test` |
| T-03 | 仓储与租户解析（X-Tenant 头） | S-01, S-05 | infra/security | `dcc-infra/src/main/java/**`, `dcc-security/src/main/java/**` | `./mvnw -q test` |
| T-04 | 用例：创建租户、分配套餐、记录用量、生成账单、配额检查 | S-01..S-04 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-05 | 管理 API `/api/admin/*` | S-01..S-05 | adapter | `dcc-client`, `dcc-adapter-web` | `./mvnw -q test` |

## 完成定义

- 配额与停用检查在用例入口执行。
- 账单只汇总已有计量，不推断。
