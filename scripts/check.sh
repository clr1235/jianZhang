#!/bin/sh
set -eu

root=$(CDPATH='' cd "$(dirname "$0")/.." && pwd)
cd "$root"

# Prefer optional local toolchains without changing the user's shell settings.
if [ -x "$root/.tools/node/bin/node" ]; then
  export PATH="$root/.tools/node/bin:$PATH"
fi
if [ -x "$root/.tools/zulu/Contents/Home/bin/java" ]; then
  export JAVA_HOME="$root/.tools/zulu/Contents/Home"
fi

(
  cd frontend
  pnpm install --frozen-lockfile
  pnpm check
)
(
  cd backend
  case "${1:-}" in
    "") ./mvnw -B -ntp clean verify ;;
    --deployment) ./mvnw -B -ntp -Pdeployment clean verify ;;
    *) echo "Usage: ./scripts/check.sh [--deployment]" >&2; exit 2 ;;
  esac
)
