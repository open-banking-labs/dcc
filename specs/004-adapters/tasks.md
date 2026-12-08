# 双入口 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | `dcc-client` 请求/响应 DTO | S-01..S-06 | adapter | `dcc-client/src/main/java/**` | `./mvnw -q -pl dcc-client test` |
| T-02 | REST 控制器与统一异常处理 | S-01, S-02, S-03, S-06 | web | `dcc-adapter-web/src/main/java/**` | `./mvnw -q -pl dcc-adapter-web test` |
| T-03 | MCP 工具（search/describe/validate/apply/map/generate/impact） | S-04, S-05 | mcp | `dcc-adapter-mcp/src/main/java/**` | `./mvnw -q -pl dcc-adapter-mcp test` |
| T-04 | 入口一致性契约测试 | S-04 | test | `dcc-bootstrap/src/test/**` | `./mvnw -q test` |
| T-05 | 可启动应用：主类、配置、H2 dev profile | S-01 | bootstrap | `dcc-bootstrap/src/**` | `./mvnw -q -pl dcc-bootstrap test` |

## 完成定义

- `./mvnw -q test` 全绿。
- 控制器不含业务判断，只做 DTO 映射与调用用例。
- MCP 工具描述包含：何时用、何时不用、一个示例、错误码。
