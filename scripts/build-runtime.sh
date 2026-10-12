#!/usr/bin/env bash
# Makes a trimmed Java runtime (java.base only, about 40 MB) that ships inside
# the app, so the finished app runs on a Mac with no Java installed.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/engine/build/runtime"

modules="$(jdeps --print-module-deps --ignore-missing-deps "$root/engine/build/quicksearch-engine.jar" 2>/dev/null | tail -n 1)"
rm -rf "$out"
jlink --add-modules "${modules:-java.base}" \
  --strip-debug --no-man-pages --no-header-files --compress=zip-6 \
  --output "$out"
echo "runtime: $out ($(du -sh "$out" | cut -f1))"
