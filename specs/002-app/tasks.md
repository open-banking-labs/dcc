# 用例层 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | 用例骨架：命令/结果记录、`Clock`、`IdGenerator`、事务边界 | 全部 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-02 | `SearchUseCase`：跨概念/字典/实体检索，带 usageCount | S-01 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-03 | `ValidateUseCase`：构建候选对象并收集违规，不落库 | S-02 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-04 | `ApplyUseCase`：创建/扩展；兼容自动，破坏性建 ChangeRequest | S-03, S-04, S-05 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-05 | `MapUseCase`：物化并保存 | S-06 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-06 | `DescribeUseCase`：读取并展开引用 | S-07 | app | `dcc-app/src/main/java/**` | `./mvnw -q -pl dcc-app test` |
| T-07 | 基础设施适配：实现 `ConceptRepository`、`DictionaryRepository`、`EntityRepository`、`MaterializationStore`、`ReferenceCounter` | S-01..S-06 | infra | `dcc-infra/src/main/java/**` | `./mvnw -q -pl dcc-infra test` |
| T-08 | 用例测试：内存桩覆盖 S-01..S-07 | 全部 | app | `dcc-app/src/test/**` | `./mvnw -q -pl dcc-app test` |

## 完成定义

- `./mvnw -q test` 全绿。
- 用例类不出现 `org.springframework.web` 或 MCP 类型。
- 命令对象是 record，字段与 `contracts/mcp-tools.md` 的入参一致。
- 破坏性变更不写新版本，只写 `ChangeRequest`。
