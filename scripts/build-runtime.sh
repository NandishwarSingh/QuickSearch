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

# jlink marks the license files read-only. The app bundler clears extended
# attributes on every file it packs, and that fails on read-only files.
chmod -R u+w "$out"

# On macOS, give every binary in the runtime an ad-hoc signature so the app's
# own signature can seal them. No hardened runtime here: the JVM's JIT needs
# to write executable memory.
if [ "$(uname -s)" = "Darwin" ]; then
  find "$out" -type f \( -perm -u+x -o -name '*.dylib' \) -print0 |
    while IFS= read -r -d '' f; do
      if file -b "$f" | grep -q 'Mach-O'; then
        codesign --force --sign - "$f"
      fi
    done
fi

echo "runtime: $out ($(du -sh "$out" | cut -f1))"
