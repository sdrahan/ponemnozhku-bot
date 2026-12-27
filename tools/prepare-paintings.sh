#!/usr/bin/env bash
# Crops every image in paintings-originals/ that has a line in the index, and draws contact sheets to target/paintings.
# See docs/paintings.md.
set -euo pipefail
cd "$(dirname "$0")/.."
./mvnw -q -B test-compile
LIBRARIES="$(find "${HOME}/.m2/repository" \( -name 'spring-context-[0-9]*.jar' -o -name 'slf4j-api-2*.jar' \) \
  ! -name '*sources*' | tr '\n' ':')"
java -Xmx1g -Dorg.slf4j.simpleLogger.defaultLogLevel=off -cp "target/classes:target/test-classes:$LIBRARIES" \
  dev.drahan.ponemnozhku.painting.PreparePaintings paintings-originals 2>&1 | grep -v SLF4J
