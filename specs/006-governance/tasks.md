# 治理 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | `QualityRule` 聚合 + 校验类型 | S-05 | domain | `dcc-domain/src/main/java/**/governance/**` | `./mvnw -q -pl dcc-domain test` |
| T-02 | `ChangeRequest` 状态机与批准载荷 | S-01, S-02, S-03 | domain | 同上 | 同上 |
| T-03 | V2 迁移：quality_rule、audit_entry | S-05 | infra | `dcc-infra/src/main/resources/db/migration/**` | `./mvnw -q -pl dcc-infra test` |
| T-04 | 仓储与审计写入 | S-01..S-05 | infra | `dcc-infra/src/main/java/**` | 同上 |
| T-05 | 用例：审批、规则 CRUD、规则求值 | S-01..S-05 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-06 | REST 与 MCP 暴露 | S-01..S-05 | adapter | `dcc-client`、`dcc-adapter-*` | `./mvnw -q test` |

## 完成定义

- 审批与拒绝都写入审计。
- 质量规则求值在 `validate` 与 `generate` 两个用例中复用同一实现。
