#!/usr/bin/env bash
# End-to-end run with the backend in JWT mode and a bearer token in the console.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
base="http://localhost:18091"

# Some local setups keep node under fnm but do not put it on the non-interactive PATH.
if ! command -v node >/dev/null 2>&1; then
  for candidate in "$HOME"/.local/share/fnm/node-versions/*/installation/bin; do
    if [ -x "$candidate/node" ]; then
      export PATH="$candidate:$PATH"
      break
    fi
  done
fi

secret="${DCC_JWT_SECRET:-}"
if [ -z "$secret" ]; then
  secret="dcc-e2e-jwt-default-secret-0123456789abcdef"
  echo "DCC_JWT_SECRET 未设置，使用本地 E2E 默认密钥（请勿用于生产）" >&2
fi

token="$(DCC_JWT_SECRET="$secret" node -e '
const crypto = require("crypto")
const now = Math.floor(Date.now() / 1000)
const encode = (value) => Buffer.from(JSON.stringify(value)).toString("base64url")
const header = encode({ alg: "HS256", typ: "JWT" })
const payload = encode({
  sub: "e2e",
  tenant_id: "00000000-0000-0000-0000-000000000001",
  roles: ["DCC_ADMIN", "DCC_WRITER", "DCC_READER"],
  exp: now + 3600,
  iat: now,
})
const data = `${header}.${payload}`
process.stdout.write(`${data}.${crypto.createHmac("sha256", process.env.DCC_JWT_SECRET).update(data).digest("base64url")}`)
')"

echo "== build console and backend =="
bash "$root/scripts/build-console.sh"
cd "$root"
./mvnw -q -DskipTests package

jars=("$root"/dcc-bootstrap/target/dcc-bootstrap-*.jar)
jar="${jars[0]}"
if [ ! -f "$jar" ]; then
  echo "未找到 backend jar: $root/dcc-bootstrap/target/dcc-bootstrap-*.jar" >&2
  exit 1
fi

if curl -fsS --max-time 2 "$base/actuator/health" >/dev/null 2>&1; then
  echo "端口 18091 已有服务响应，请先释放该端口" >&2
  exit 1
fi

tmpdir="$(mktemp -d /tmp/dcc-e2e-jwt.XXXXXX)"
db_url="jdbc:h2:file:$tmpdir/dcc-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_ON_EXIT=FALSE"
log="$tmpdir/app.log"

cleanup() {
  local status=$?
  trap - EXIT INT TERM
  if [ -n "${APP_PID:-}" ]; then
    kill "$APP_PID" 2>/dev/null || true
    wait "$APP_PID" 2>/dev/null || true
  fi
  rm -rf "$tmpdir"
  exit "$status"
}
trap cleanup EXIT INT TERM

echo "== start backend in JWT mode on port 18091 =="
DCC_SECURITY_MODE=jwt \
DCC_SECURITY_JWT_SECRET="$secret" \
SPRING_DATASOURCE_URL="$db_url" \
  java -jar "$jar" --server.port=18091 >"$log" 2>&1 &
APP_PID=$!

echo "== wait for $base/actuator/health =="
ready=0
for _ in $(seq 1 90); do
  if ! kill -0 "$APP_PID" 2>/dev/null; then
    echo "后端进程已退出；日志：" >&2
    cat "$log" >&2
    exit 1
  fi
  health="$(curl -fsS --max-time 2 "$base/actuator/health" 2>/dev/null || true)"
  if [[ "$health" == *'"status":"UP"'* ]]; then
    ready=1
    break
  fi
  sleep 1
done
if [ "$ready" -ne 1 ]; then
  echo "后端未在 90 秒内就绪；日志：" >&2
  tail -100 "$log" >&2
  exit 1
fi

echo "== run Playwright with DCC_E2E_TOKEN =="
(
  cd "$root/dcc-console"
  DCC_E2E_URL="$base" DCC_E2E_TOKEN="$token" npx playwright test
)
