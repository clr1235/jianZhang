#!/bin/sh
set -eu

root=$(CDPATH='' cd "$(dirname "$0")/.." && pwd)
cd "$root"
if [ -x "$root/.tools/zulu/Contents/Home/bin/java" ]; then
  export JAVA_HOME="$root/.tools/zulu/Contents/Home"
fi

./scripts/check.sh --deployment
# Maven gives reproducible JARs a fixed timestamp. Avoid reusing an older Jib file layer.
./backend/mvnw -B -ntp -f deploy/pom.xml clean
# Jib expects a classes directory even though this module only stages the verified JAR.
mkdir -p deploy/target/classes
./backend/mvnw -B -ntp -f deploy/pom.xml -Djib.baseImageCache="$root/.tools/jib05" jib:buildTar
