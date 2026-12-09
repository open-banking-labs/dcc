# ADR-0010：默认 dev、可选 JWT 的鉴权模型

- 状态：已接受
- 日期：2026-12-09
- 决策者：项目负责人

## 背景

v2 的应用默认没有安全过滤链：REST、MCP 与控制台全部匿名可访问，
`TenantProvider` 固定返回默认租户。这让本地演示与 112 个现有测试保持简单，
但无法用于共享部署：没有调用方身份，也没有租户隔离。

需要具备两个能力且互不干扰：

1. 本地/演示仍然开箱可用，既有测试不因鉴权而改变断言；
2. 部署时可以用 Bearer JWT 强制认证、按角色授权，并从 token 解析租户。

## 决策

- 新增 `dcc.security.mode`，取值 `dev | jwt`，默认 `dev`。
- `dev` 模式：`SecurityFilterChain` permitAll，`TenantProvider` 返回
  `dcc.security.dev-tenant-id`（默认 `00000000-0000-0000-0000-000000000001`）。
- `jwt` 模式：`oauth2ResourceServer` + HS256 对称密钥
  （`NimbusJwtDecoder.withSecretKey`，密钥至少 32 字节）。
  - `dcc.security.jwt.tenant-claim`（默认 `tenant_id`）解析为 UUID 租户，
    缺失或非法抛 `DomainException(FORBIDDEN)`。
  - `roles` claim 是字符串数组，原样映射为 authorities（无 `SCOPE_` / `ROLE_` 前缀）。
  - 授权：`/actuator/health`、`/error`、`/`、`/index.html`、`/assets/**` 与
    无扩展名前端路由 permitAll；`/api/admin/**` 要 `DCC_ADMIN`；
    `/mcp/**` 要 `DCC_WRITER` 或 `DCC_ADMIN`；`/api/v1/**` 的 GET 要
    `DCC_READER`/`DCC_WRITER`/`DCC_ADMIN`，非 GET 要 `DCC_WRITER`/`DCC_ADMIN`；
    其余端点要求已认证。
  - 401/403 统一返回 JSON `{code, message, traceId}`。
- 两个 `TenantProvider` 由 `@ConditionalOnProperty` 互斥选择，应用侧不再提供固定租户 bean。

## 理由

1. 默认 dev 是对既有行为的兼容：测试与演示不需要准备 token，也不需要改断言。
2. 授权判断留在服务端；客户端（控制台、CLI）只负责携带 token，不判断权限。
3. 直接把 `roles` 映射为 `DCC_READER` 等 authority，避免 `ROLE_` 前缀造成契约与配置重复。
4. 租户来自 token 而不是请求头，避免调用方伪造 `X-Tenant-Id`。
5. HS256 对称密钥只需一个配置项；资源服务器与签发方共享密钥即可，适合当前单部署阶段。

## 代价与缓解

| 代价 | 缓解 |
|---|---|
| dev 模式等同于无鉴权 | 仅用于本地/演示；生产 compose 注释明确要求切 `jwt` 并提供密钥 |
| HS256 共享密钥意味着签发方也能验签/签发 | 后续若多服务签发，换成非对称密钥并只分发公钥 |
| 角色名与 authority 同名，语义靠约定 | 三个角色常量集中在授权规则中，由 `AuthSecurityTest` 覆盖 |
| 无扩展名静态路由用正则白名单，新增前端路径需同步 | 规则复用 `SpaWebConfiguration` 的保留前缀，测试覆盖典型路径 |

## 被否决的方案

- **所有模式都强制 JWT**：会破坏现有 112 个测试和开箱演示，且演示密钥难以安全分发。
- **请求头传租户 ID**：调用方可任意切换租户，无法作为隔离边界。
- **用 `hasRole("READER")`**：Spring 会自动加 `ROLE_` 前缀，与 token 里的 `DCC_READER` 不一致。
- **引入独立 Identity Provider 适配器**：当前没有多租户 IdP 需求，增加依赖与部署面，超出本轮范围。
