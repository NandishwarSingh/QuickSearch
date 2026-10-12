#!/usr/bin/env bash
# Builds the engine and runs its tests.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/engine/build"

"$root/scripts/build-engine.sh"
rm -rf "$out/test-classes"
mkdir -p "$out/test-classes"
find "$root/engine/src/test/java" -name '*.java' > "$out/test-sources.txt"
javac -encoding UTF-8 --release 21 -cp "$out/classes" -d "$out/test-classes" @"$out/test-sources.txt"
java -cp "$out/classes:$out/test-classes" quicksearch.TestRunner
