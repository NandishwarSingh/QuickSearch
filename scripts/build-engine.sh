#!/usr/bin/env bash
# Compiles the Java engine into engine/build/quicksearch-engine.jar.
# Needs only a JDK (21 or newer).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/engine/build"

rm -rf "$out/classes"
mkdir -p "$out/classes"
find "$root/engine/src/main/java" -name '*.java' > "$out/sources.txt"
javac -encoding UTF-8 --release 21 -Xlint:all -Werror -d "$out/classes" @"$out/sources.txt"
jar --create --file "$out/quicksearch-engine.jar" --main-class quicksearch.api.Main -C "$out/classes" .
echo "engine: $out/quicksearch-engine.jar"
