# MCP 工具契约

> 状态：v2 草案
> 更新：2026-12-10
> 工具名不带前缀，命名空间由 server 承担。所有工具与 REST 共用 `dcc-app` 的同一用例。
> 工具由 `DccTool` bean 注册：新增工具只需在 `dcc-adapter-mcp` 增加一个 `@Component`，`McpToolRegistry` 自动收集并注册。
> Resource 由 `McpResourceRegistry` 注册为 MCP Resource Template；Prompt 由 `McpPromptRegistry` 收集 `DccPrompt` bean 后注册；Completion 由 `McpCompletionRegistry` 生成 `SyncCompletionSpecification` 后注册。三者都由 Spring AI 2.1 的 server 自动装配收集。

## 0. 设计规则

1. **描述即 prompt**：每个工具描述必须写清「什么时候用」「什么时候不用」「一个最小示例」「错误码」。
2. **语义化返回**：返回 `code`、`name`，不返回裸 UUID。
3. **引用展开**：凡返回字段，内联所引用字典项的 `code`、`dataType`、约束。
4. **体积上限**：单次返回 ≤ 32KB；超出返回摘要 + 子资源 URI。
5. **结构化错误**：失败返回 `{code, message, details}`，见 [error-codes](error-codes.md)。
6. **少而准**：不按 REST endpoint 一一映射；一个工具对应 Agent 的一个决策点。

## 1. Tools

### `search` · 复用检查

**什么时候用**：准备新建概念、字段、实体、表或接口之前，先确认有没有现成的。
**什么时候不用**：已知 `code` 要看完整定义 → 用 `describe`；要算影响面 → 用 `impact`。

```json
{
  "query": "客户手机号",
  "kinds": ["CONCEPT", "DICTIONARY", "ENTITY"],
  "limit": 10
}
```

返回：

```json
{
  "results": [
    {
      "kind": "DICTIONARY",
      "code": "phone.mobile",
      "name": "手机号",
      "summary": "STRING(32)，必填，模式 ^1[3-9]\\d{9}$",
      "status": "ACTIVE",
      "usageCount": 12,
      "score": 0.93
    }
  ]
}
```

错误：`VALIDATION_FAILED`。
`usageCount` 必须真实统计：指向该目标的引用条数（例如 3 个实体字段引用它，则为 3）。它是 Agent 判断“该复用还是新建”的主要依据。

### `describe` · 详情

**什么时候用**：拿到 code 后要看完整定义；或需要读某个版本的实体。
**什么时候不用**：只知道自然语言描述 → 先 `search`。

```json
{ "kind": "ENTITY", "code": "customer", "version": "1.2.0" }
```

返回：对象本体 + `references`（展开的字典项）+ `lineage`（上游概念、下游载体）。
错误：`NOT_FOUND`。

### `validate` · 校验

**什么时候用**：提交前自检；或想预判一次变更是不是破坏性的。
**什么时候不用**：已经确定要写入 → 直接 `apply`（它内部会校验）。

```json
{
  "kind": "ENTITY",
  "payload": { "code": "customer", "fields": [] },
  "baseVersion": "1.1.0"
}
```

返回：

```json
{
  "valid": false,
  "changeKind": "BREAKING",
  "violations": [
    { "code": "IDENTITY_AMBIGUOUS", "path": "fields", "message": "必须恰好一个 identity 字段", "fix": "设置 identity=true" }
  ],
  "warnings": []
}
```

`validate` 不落库，不产生副作用。

### `apply` · 写入

**什么时候用**：确认要创建或扩展元数据。
**什么时候不用**：只想检查 → 用 `validate`。

```json
{
  "kind": "ENTITY",
  "payload": { "code": "customer", "conceptCode": "customer", "fields": [] },
  "mode": "CREATE",
  "message": "feat(customer): add entity"
}
```

返回（兼容扩展）：

```json
{ "code": "customer", "version": "1.2.0", "status": "ACTIVE", "changeKind": "COMPATIBLE" }
```

返回（破坏性变更）：

```json
{ "code": "customer", "changeKind": "BREAKING", "changeRequestId": "...", "status": "PENDING_APPROVAL" }
```

规则：

- `message` 必填，commit-style。
- `COMPATIBLE` 立即生效；`BREAKING` 只建变更请求，不写新版本。
- 新建实体的初始版本为 `1.0.0`。
- `EXTEND` 支持两种载荷：显式 `addFields` / `removeFields`，或全量 `fields`（按 code 差集推导新增与删除）。

错误：`CODE_DUPLICATE`、`CONSTRAINT_LOOSER`、`EXTENDS_CYCLE`、`BREAKING_REQUIRES_APPROVAL`。

### `map` · 物化映射

**什么时候用**：实体定稿后，把它落到表、接口或消息。
**什么时候不用**：还没确定实体版本 → 先 `apply`。

```json
{
  "entityCode": "customer",
  "entityVersion": "1.2.0",
  "applicationCode": "crm",
  "targetKind": "TABLE",
  "targetName": "customer",
  "fieldMappings": [{ "fieldCode": "mobile", "targetField": "mobile", "masking": "PARTIAL" }],
  "omittedFields": []
}
```

返回：

```json
{ "materializationId": "...", "artifacts": [{ "kind": "TABLE", "ref": "crm.customer", "contentHash": "sha256:..." }] }
```

错误：`REQUIRED_FIELD_UNMAPPED`、`TARGET_DUPLICATE`、`TARGET_TYPE_NARROWED`、`MASKING_MISSING`、`FK_TARGET_MISSING`。

### `generate` · 生成

**什么时候用**：需要一个可落库、可交付的产物。
**什么时候不用**：只想看定义 → `describe`。

```json
{
  "entityCode": "customer",
  "entityVersion": "1.2.0",
  "applicationCode": "crm",
  "targetKind": "TABLE",
  "targetName": "customer",
  "format": "DDL"
}
```

`format` ∈ `DDL` | `OPENAPI` | `DTO` | `VALIDATION`。
返回：

```json
{
  "modelRef": "customer@sha256:abc...",
  "files": [{ "name": "customer.sql", "mediaType": "text/x-sql", "sha256": "...", "content": "..." }]
}
```

错误：`NOT_FOUND`、`GENERATION_FAILED`。

### `impact` · 影响面

**什么时候用**：准备改或弃用一个定义之前。
**什么时候不用**：刚建的东西，确定没人引用。

```json
{ "kind": "DICTIONARY", "code": "phone.mobile", "change": "DEPRECATE" }
```

返回：

```json
{
  "total": 3,
  "impacts": [
    { "kind": "ENTITY", "code": "customer", "field": "mobile", "reason": "references", "severity": "BREAKING" }
  ]
}
```

错误：`NOT_FOUND`。

### `drift` · 漂移检查

**什么时候用**：生成并落库之后；或怀疑有人绕过平台改过表/接口。
**什么时候不用**：还没生成过。

```json
{ "applicationCode": "crm", "environmentCode": "dev", "scope": ["TABLE"] }
```

返回：

```json
{
  "checkedAt": "2026-12-08T09:00:00Z",
  "findings": [
    { "kind": "TABLE", "target": "crm.customer", "path": "indexes.idx_mobile", "expected": null, "actual": "CREATE INDEX ...", "severity": "ERROR" }
  ]
}
```

无漂移时 `findings` 为空数组。错误只在检查无法执行时抛出。

### `export` · 创建导出任务

**什么时候用**：要把字典、接口文档或 DDL 导出成文件时；创建后立即返回，不等待渲染完成。
**什么时候不用**：只想看支持哪些类型、格式与方言 → 先读 `GET /api/v1/exports/catalog`；要查已创建任务 → `export-status`。

```json
{
  "type": "DDL",
  "format": "SQL",
  "applicationCode": "crm",
  "codes": ["customer"],
  "dialect": "MYSQL",
  "templateCode": "default-ddl"
}
```

- `type` ∈ `API_DOC` | `DICTIONARY` | `DDL`；`format` 必须是该类型支持的格式（DDL → SQL）。
- `dialect` 只在 DDL 时使用，取值是**由 `/exports/catalog` 动态返回的 code**（如 `POSTGRESQL`、`MYSQL`、`ORACLE`、`TIDB`、`OCEANBASE`），留空用 `POSTGRESQL`。新增方言只需注册实现，不改本契约。
- `applicationCode` / `codes` 留空表示整个租户；`templateCode` 留空用类型默认模板。

返回：`{ "id": "...", "status": "PENDING" }`。
错误：`VALIDATION_FAILED`（类型/格式/方言/模板不合法）。

### `export-status` · 查询导出任务

**什么时候用**：拿到 `export` 返回的 `id` 后轮询状态，成功时取 `fileName`。
**什么时候不用**：还没有任务 id；要下载文件内容 → `GET /api/v1/exports/{id}/file`。

```json
{ "id": "5c1e..." }
```

返回：

```json
{ "id": "5c1e...", "status": "SUCCEEDED", "fileName": "5c1e...-ddl.sql" }
```

`status` ∈ `PENDING` | `RUNNING` | `SUCCEEDED` | `FAILED`；未成功时 `fileName` 为 `null`。错误：`NOT_FOUND`、`VALIDATION_FAILED`（id 非法）。

## 2. Resources

只读、按 URI 定位、可缓存。返回体遵守引用展开与体积上限。

**实现状态（2026-12-10）**：7 个参数化 URI 已实现，以 MCP Resource Template 注册；`resources/templates/list` 返回 7 项，`resources/read` 按模板匹配。

| URI | 内容 | 状态 |
|---|---|---|
| `meta://concept/{code}` | 概念 + 别名 + 引用计数 | 已实现 |
| `meta://dictionary/{code}` | 字典项完整定义 | 已实现 |
| `meta://dictionary/{group}` | 分组摘要列表 | 已实现 |
| `meta://entity/{code}@{version}` | 实体完整定义，字段内联字典项 | 已实现 |
| `meta://entity/{code}/fields` | 仅字段列表 | 已实现 |
| `meta://table/{application}/{name}` | 载体表结构 | 已实现 |
| `meta://api/{application}/{code}` | 载体接口定义 | 已实现 |

实现约定：

- 返回 `mimeType` 固定为 `application/json`。实体与载体资源中的字段内联所引用字典项的 `code`、`dataType`、`required`、`length`、`precision`、`scale`、`pattern`、`enumValues`、`sensitivity`，调用方不再二次查询字典。
- `meta://concept/{code}` 与 `meta://dictionary/{code}` 的 `usageCount` 来自真实引用计数。
- **字典分组**：group 是字典 code 第一个 `.` 之前的部分（`phone.mobile` → `phone`）；code 不含 `.` 时 group 就是 code 本身。返回体为 `{group, items:[{code,name,dataType,length,precision,scale,required,pattern,enumValues,sensitivity,status}]}`，`items` 按 `code` 升序，包含该分组的全部状态（DRAFT/ACTIVE/DEPRECATED）。
- `meta://dictionary/{code}` 与 `meta://dictionary/{group}` 共享同一 URI 形状，因此 `resources/read` 按值判定：先按字典 code 精确查找，命中返回字典项完整定义；未命中则按 group 解释。两者都不命中返回 `-32002`。`items: []` 是合法的空分组载荷；由于分组由已有 code 派生，当前数据下空分组等价于分组不存在（`-32002`）。
- 单条正文超过 32KB 时返回截断信封 `{truncated:true, uri, message, excerpt}`；`message` 指向更细粒度的子资源 URI（如 `meta://entity/{code}/fields`），不会返回半截非法 JSON。分组列表同样受该预算约束。
- 模板不匹配或对象不存在均返回 JSON-RPC `-32002`（`RESOURCE_NOT_FOUND`）；模板命中但参数非法返回 `-32602`（`INVALID_PARAMS`）。
- 参数化 URI 属于 MCP 的 `resources/templates/list`，因此 `resources/list` 只列出无参数资源，当前为空；这不是能力缺失。
- Resource 不提供写操作；写一律走 Tool。

## 3. Prompts

**实现状态（2026-12-09）**：2 个 Prompt 已实现；`prompts/list` 返回 2 项，`prompts/get` 返回一条 `role=user` 的文本消息。

| 名称 | 参数 | 用途 |
|---|---|---|
| `generate-table` | `entityCode`（必填）、`entityVersion`（必填）、`applicationCode`（必填）、`targetName`（必填）、`dialect`（可选，默认 `POSTGRESQL`） | 从实体 + 映射生成建表方案，要求先校验再生成 |
| `review-change` | `changeRequestId`（必填）、`applicationCode`（可选） | 对一次变更生成评审清单，重点列出破坏性与引用 |

- `generate-table` 的正文强制顺序 `describe → validate → map → generate`；未通过 `validate` 不得 `map`，未经过 `map` 不得手写 DDL。
- `review-change` 的正文要求先读取变更请求、再用 `describe`/`impact` 补齐证据，最后输出破坏性、引用面、版本与审批、载体影响与结论（`APPROVE` / `REQUEST_CHANGES` / `REJECT`）。
- 缺少必填参数返回 `-32602`（`INVALID_PARAMS`）。
- Prompt 只渲染指令，不写元数据，也不自动执行破坏性变更。

## 4. Completion

**实现状态（2026-12-10）**：已实现。`initialize` 声明的 capabilities 包含 `completions`；`completion/complete` 对下列引用返回候选。

SDK 依据（`io.modelcontextprotocol.sdk:mcp-core:2.2.0`，经 jar 校验）：

- `McpSchema.CompleteRequest` / `CompleteResult` / `CompleteReference`（`PromptReference`、`ResourceReference`）。
- `McpServerFeatures.SyncCompletionSpecification(referenceKey, completionHandler)`。
- `McpServer.SyncSpecification.completions(List<SyncCompletionSpecification>)`。
- `McpSyncServer` **没有** `addCompletion`；编程式注册走 Spring AI 2.1 自动装配收集的 `List<SyncCompletionSpecification>` bean，与 Resource Template、Prompt 的注册方式一致。

支持的引用与参数：

| ref | argument | 候选 |
|---|---|---|
| prompt `generate-table` | `entityCode` | 实体 code |
| prompt `generate-table`、`review-change` | `applicationCode` | 已物化应用 code |
| resource `meta://concept/{code}` | `code` | 概念 code |
| resource `meta://dictionary/{code}` | `code` | 字典 code |
| resource `meta://dictionary/{group}` | `group` | 字典分组（code 首个 `.` 之前的部分） |
| resource `meta://entity/{code}@{version}`、`meta://entity/{code}/fields` | `code` | 实体 code |
| resource `meta://table/{application}/{name}`、`meta://api/{application}/{code}` | `application` | 已物化应用 code |

规则：

- 前缀过滤大小写不敏感；结果按 code 升序；每次最多返回 100 个。`completion.total` 是过滤后的总数，`completion.hasMore` 表示是否被 100 截断。
- 无匹配返回 `completion.values: []`，不是错误；未覆盖的参数名或引用类型同样返回空候选。
- 候选来自与 Tool 相同的租户内读模型：concept/dictionary/entity 的 search，application 来自已物化载体；不新增索引或缓存。
- **URI 形状冲突**：`meta://dictionary/{code}` 与 `meta://dictionary/{group}` 都能匹配任意单段 URI。SDK 解析 `ref/resource` 时会把引用模板本身与已注册模板匹配并取第一个命中，可能把 group 引用按 code 模板校验而误报 `-32602`。`dcc-adapter-mcp` 因此通过 `McpSyncServerCustomizer` 安装 `DccUriTemplateManagerFactory`：只有引用模板与注册模板的变量名完全一致时才视为模板匹配；具体 URI 的读取与订阅仍走 SDK 默认匹配。

## 5. 与 REST 的对应

| Tool | REST |
|---|---|
| `search` | `GET /api/v1/search` |
| `describe` | `GET /api/v1/{kind}/{code}` |
| `validate` | `POST /api/v1/{kind}/validate` |
| `apply` | `POST /api/v1/{kind}` / `PATCH` |
| `map` | `POST /api/v1/materializations` |
| `generate` | `POST /api/v1/generate` |
| `impact` | `GET /api/v1/impact` |
| `drift` | `POST /api/v1/drift` |
| `export` | `POST /api/v1/exports`（方言 code 来自 `GET /api/v1/exports/catalog`） |
| `export-status` | `GET /api/v1/exports/{id}` |

两者必须调用同一用例；契约测试断言同一请求在两种入口返回一致。
