# 生成器 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | 生成上下文：`GenerationInput`（实体版本 + 映射 + 字典项） | 全部 | generator | `dcc-generator/src/main/java/**` | `./mvnw -q -pl dcc-generator test` |
| T-02 | 类型映射：DataTypes → SQL / Java / OpenAPI | S-01, S-04, S-06 | generator | 同上 | 同上 |
| T-03 | DDL 模板与渲染（主键、索引、`model@sha256` 头） | S-01, S-02 | generator | 同上 + `src/main/resources/templates/**` | 同上 |
| T-04 | OpenAPI 3.1 输出 | S-03 | generator | 同上 | 同上 |
| T-05 | DTO record 输出 | S-04 | generator | 同上 | 同上 |
| T-06 | 确定性测试（两次生成字节相同） | S-05 | generator | `src/test/**` | 同上 |

## 完成定义

- `./mvnw -q test` 全绿。
- 生成结果用 `GeneratedFile(name, mediaType, content, sha256)` 表达。
- 模板使用 Thymeleaf TEXT 模式，不做 HTML 转义。
