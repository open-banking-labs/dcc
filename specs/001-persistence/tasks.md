# 持久化 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | Flyway baseline（租户、概念、字典、实体、版本、映射、引用、变更请求） | S-05 | infra | `dcc-infra/src/main/resources/db/migration/**` | `./mvnw -q -pl dcc-infra test` |
| T-02 | Concept / DictionaryItem 的 JPA 实体、Mapper、仓储 | S-01, S-06 | infra | `dcc-infra/src/main/java/**` | `./mvnw -q -pl dcc-infra test` |
| T-03 | 实体快照读写（版本不可变、按版本读取、哈希校验） | S-02, S-03 | infra | `dcc-infra/src/main/java/**` | `./mvnw -q -pl dcc-infra test` |
| T-04 | 引用投影（保存实体时同步 reference 表） | S-04 | infra | `dcc-infra/src/main/java/**` | `./mvnw -q -pl dcc-infra test` |
| T-05 | 租户隔离（所有查询带 tenant_id） | S-06 | infra | `dcc-infra/src/main/java/**` | `./mvnw -q -pl dcc-infra test` |
| T-06 | H2 测试配置与集成测试 | S-01..S-06 | infra | `dcc-infra/src/test/**`, `dcc-infra/src/test/resources/**` | `./mvnw -q -pl dcc-infra test` |

## 完成定义

- `./mvnw -q -pl dcc-infra test` PASS。
- 迁移脚本命名 `V1__baseline.sql`。
- 测试使用 H2（PostgreSQL 模式），不依赖 Docker。
- 快照 content 用 `text` 存规范化 JSON，不在数据库里存 Java 序列化。
