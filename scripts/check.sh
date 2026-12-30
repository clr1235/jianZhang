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
  ./mvnw -B -ntp clean verify
  "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar target/jianzhang-backend-*.jar
)
