#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
for file in versions/*.properties; do
  version="$(basename "$file" .properties)"
  ./gradlew assemble -Pmc="$version"
done
for dir in versions/*/; do
  if [ -f "$dir/settings.gradle.kts" ]; then
    ./gradlew -p "$dir" assemble
    cp "$dir"/build/libs/cxvisuals-*+*[0-9].jar build/libs/
  fi
done
ls -1 build/libs/*.jar
