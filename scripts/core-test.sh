#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -d "$tmp" src/main/java/dev/bruz/terrain/core/*.java src/test/java/dev/bruz/terrain/core/*.java
java -cp "$tmp" dev.bruz.terrain.core.CoreTest "$@"
