#!/usr/bin/env bash
# Builds QuickSearch on a Mac and puts QuickSearch.app on your Desktop.
#
#   ./build-mac.sh              build everything, run the tests, install to ~/Desktop
#   ./build-mac.sh --skip-tests skip the engine tests
#
# Run it from a clone of the repo. Run on its own, it clones the repo into
# ~/QuickSearch first. Anything missing (Xcode command line tools,
# Homebrew, JDK 21, Node, Rust) gets installed. The first build takes 5 to
# 10 minutes, later ones about a minute.
#
# Written for the bash 3.2 that ships with macOS.
set -euo pipefail

REPO_URL="https://github.com/NandishwarSingh/QuickSearch.git"
BRANCH="${QS_BRANCH:-main}"
SKIP_TESTS=0
for arg in "$@"; do
  case "$arg" in
    --skip-tests) SKIP_TESTS=1 ;;
    -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

step() { printf '\n\033[1m%s\033[0m\n' "$*"; }
info() { printf '  %s\n' "$*"; }
fail() { printf '\n\033[31m%s\033[0m\n' "$*" >&2; exit 1; }

[ "$(uname -s)" = "Darwin" ] || fail "This script is for macOS. On Linux, see the README."

# ---------- where the source is ----------
here="$(cd "$(dirname "$0")" && pwd)"
if [ -d "$here/engine" ] && [ -d "$here/app" ]; then
  ROOT="$here"
else
  ROOT="$HOME/QuickSearch"
  if [ -d "$ROOT/.git" ]; then
    step "Updating the source in $ROOT"
    git -C "$ROOT" fetch --quiet origin "$BRANCH"
    git -C "$ROOT" checkout --quiet "$BRANCH"
    git -C "$ROOT" pull --quiet --ff-only origin "$BRANCH"
  else
    step "Getting the source into $ROOT"
    git clone --quiet --branch "$BRANCH" "$REPO_URL" "$ROOT"
  fi
fi
cd "$ROOT"

# ---------- tools ----------
step "Checking tools"

if ! xcode-select -p >/dev/null 2>&1; then
  info "Installing the Xcode command line tools. A window will open; finish it, then run this script again."
  xcode-select --install || true
  exit 1
fi
info "Xcode command line tools: ok"

if ! command -v brew >/dev/null 2>&1; then
  for b in /opt/homebrew/bin/brew /usr/local/bin/brew; do
    [ -x "$b" ] && eval "$("$b" shellenv)" && break
  done
fi
if ! command -v brew >/dev/null 2>&1; then
  info "Installing Homebrew (it will ask for your password)"
  /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
  for b in /opt/homebrew/bin/brew /usr/local/bin/brew; do
    [ -x "$b" ] && eval "$("$b" shellenv)" && break
  done
fi
command -v brew >/dev/null 2>&1 || fail "Homebrew didn't install. See https://brew.sh and run this again."
info "Homebrew: $(brew --version | head -n 1)"

# JDK 21 or newer, for javac, jar and jlink.
JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
if [ -z "$JAVA_HOME" ] || [ ! -x "$JAVA_HOME/bin/jlink" ]; then
  if [ ! -d "$(brew --prefix)/opt/openjdk@21" ]; then
    info "Installing JDK 21"
    brew install --quiet openjdk@21
  fi
  JAVA_HOME="$(brew --prefix)/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
fi
[ -x "$JAVA_HOME/bin/jlink" ] || fail "No JDK with jlink found at $JAVA_HOME."
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
info "Java: $("$JAVA_HOME/bin/java" -version 2>&1 | head -n 1)"

node_major() { node -v 2>/dev/null | sed 's/^v\([0-9]*\).*/\1/'; }
if ! command -v node >/dev/null 2>&1 || [ "$(node_major)" -lt 22 ]; then
  info "Installing Node"
  brew install --quiet node
  brew_bin="$(brew --prefix)/bin"
  export PATH="$brew_bin:$PATH"
fi
info "Node: $(node -v)"

if ! command -v cargo >/dev/null 2>&1; then
  # shellcheck source=/dev/null
  [ -f "$HOME/.cargo/env" ] && . "$HOME/.cargo/env"
fi
if ! command -v cargo >/dev/null 2>&1; then
  info "Installing Rust"
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh -s -- -y --profile minimal
  # shellcheck source=/dev/null
  . "$HOME/.cargo/env"
elif command -v rustup >/dev/null 2>&1; then
  rustup update stable --no-self-update >/dev/null 2>&1 || true
fi
info "Rust: $(rustc --version)"

# ---------- build ----------
if [ "$SKIP_TESTS" = 1 ]; then
  step "Building the search engine"
  ./scripts/build-engine.sh
else
  step "Building the search engine and running its tests"
  ./scripts/test-engine.sh
fi

step "Packing a Java runtime into the app (so it runs without Java installed)"
./scripts/build-runtime.sh

step "Building the app"
# Copies of the runtime left by an older build can be read-only, and the
# build can't copy over them. Clear them first.
for stale in app/src-tauri/target/release/runtime app/src-tauri/target/release/engine app/src-tauri/target/release/bundle; do
  if [ -e "$stale" ]; then
    chmod -R u+w "$stale"
    rm -rf "$stale"
  fi
done
cd app
npm ci --no-audit --no-fund --loglevel=error
npx tauri build --bundles app
cd ..

BUILT="$ROOT/app/src-tauri/target/release/bundle/macos/QuickSearch.app"
[ -d "$BUILT" ] || fail "The build finished but $BUILT is missing."

# ---------- install ----------
step "Putting QuickSearch on your Desktop"
osascript -e 'tell application "QuickSearch" to quit' >/dev/null 2>&1 || true
DEST="$HOME/Desktop/QuickSearch.app"
rm -rf "$DEST"
cp -R "$BUILT" "$DEST"
# Ad-hoc signature for the whole bundle, and no quarantine flag, so it opens with a double click.
codesign --force --deep --sign - "$DEST" >/dev/null 2>&1 || true
xattr -cr "$DEST" 2>/dev/null || true

info "Done: $DEST"
info "Open it from the Desktop, or drag it into Applications."
info "Option+Space brings the window forward from anywhere while it's running."
open -R "$DEST" || true
