# 领域内核 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | 共享值对象：`Code`、`SemVer`、`Sensitivity`、`LifecycleStatus`、`DataType` | S-01, S-03 | domain | `dcc-domain/src/main/java/**/shared/**` | `./mvnw -q -pl dcc-domain test` |
| T-02 | `Concept` 聚合与别名唯一性 | S-01, S-02 | domain | `dcc-domain/src/main/java/**/catalog/**` | `./mvnw -q -pl dcc-domain test` |
| T-03 | `DictionaryItem` 聚合与类型约束 | S-03, S-04, S-09 | domain | `dcc-domain/src/main/java/**/catalog/**` | `./mvnw -q -pl dcc-domain test` |
| T-04 | `LogicalEntity` / `LogicalField` 聚合与校验 | S-04, S-05, S-06, S-07, S-08 | domain | `dcc-domain/src/main/java/**/model/**` | `./mvnw -q -pl dcc-domain test` |
| T-05 | `Materialization` / `FieldMapping` 聚合与校验 | S-10, S-11 | domain | `dcc-domain/src/main/java/**/materialize/**` | `./mvnw -q -pl dcc-domain test` |
| T-06 | 版本判定：字段级 diff → compatible / breaking | S-07, S-08 | domain | `dcc-domain/src/main/java/**/model/version/**` | `./mvnw -q -pl dcc-domain test` |
| T-07 | 引用检查：跨聚合引用清单 | S-09 | domain | `dcc-domain/src/main/java/**/catalog/**` | `./mvnw -q -pl dcc-domain test` |
| T-08 | ArchUnit 分层规则 | 全部 | domain | `dcc-domain/src/test/java/**` | `./mvnw -q -pl dcc-domain test` |

## 完成定义

- `./mvnw -q -pl dcc-domain test` 在干净树上 PASS。
- 测试方法名包含场景编号，如 `s07_compatibleExtensionBumpsMinor`。
- 领域异常只抛 `DomainException` 子类，错误码来自 `contracts/error-codes.md`。
- 不修改 `contracts/` 与 `specs/`。
