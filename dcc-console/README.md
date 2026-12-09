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
