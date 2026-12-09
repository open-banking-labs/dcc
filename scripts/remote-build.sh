#!/usr/bin/env bash
# Build on the Seoul box (Tailscale) instead of the laptop.
# Usage: scripts/remote-build.sh ./mvnw -q test
set -euo pipefail
HOST="${DCC_BUILD_HOST:-tailscale-seoul}"
DIR_REL="${DCC_BUILD_DIR:-build/dcc-v2}"
CMD="${*:-./mvnw -q test}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

echo "→ sync to $HOST:~/$DIR_REL"
rsync -az --delete \
  --exclude target --exclude node_modules --exclude dist --exclude .git \
  --exclude 'dcc-data*.db' \
  ./ "$HOST:$DIR_REL/"

echo "→ remote: $CMD"
ssh "$HOST" "set -e; export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64; cd \$HOME/$DIR_REL; $CMD"
