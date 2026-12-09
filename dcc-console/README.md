# dcc-console

DCC v2 控制台（React + Vite）。

## 本地构建与 E2E

E2E 针对**已经启动的后端 jar** running on port 18090：控制台静态资源与 API 同源，
所以 Playwright 配置里没有 `webServer`。先构建控制台并把 `dist` 复制进 jar 的静态目录
（`scripts/build-console.sh`），再从仓库根目录构建后端：

```bash
./mvnw -q -DskipTests package
java -jar dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar --server.port=18090
cd dcc-console && npm run test:e2e
```

首次运行先在 `dcc-console` 执行 `npm install`（或 `npm ci`）以及
`npx playwright install chromium`。启动 jar 后可用
`curl http://localhost:18090/actuator/health` 确认就绪。

默认目标地址是 `http://localhost:18090`；可用 `DCC_E2E_URL` 覆盖：

```bash
DCC_E2E_URL=http://localhost:18090 npm run test:e2e
```

## JWT 模式 E2E

在仓库根目录运行 `scripts/e2e-jwt.sh`：它构建控制台与 jar，用 `DCC_JWT_SECRET`
（未设置时用本地默认密钥并提示）签一个 HS256 token，以 JWT 模式在 18091 端口启动
后端（H2 文件放在 `/tmp`），随后把 token 注入浏览器 `localStorage['dcc.token']`
并运行全部 Playwright 用例；脚本退出时会关闭后端。

```bash
DCC_JWT_SECRET='至少 32 字节的本地测试密钥' bash scripts/e2e-jwt.sh
```

其中「JWT 模式创建概念」用例验证带 token 的请求可创建概念；单独运行
`npm run test:e2e` 时若没有 `DCC_E2E_TOKEN`，该用例会跳过。

控制台顶部栏的 **Token** 按钮可输入或清除 token，保存到 `localStorage` 后刷新页面；
收到 401 时页面显示「未登录或 token 失效」，已保存的 token 不会被清除。
