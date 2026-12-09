#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
console="$root/dcc-console"
static="$root/dcc-bootstrap/src/main/resources/static"

cd "$console"
node --version
npm --version
npm install
npm run build

rm -rf "$static"
mkdir -p "$static"
cp -R "$console/dist/." "$static/"
echo "console dist -> $static"
