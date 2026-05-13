#!/usr/bin/env bash
set -euo pipefail

IDEA_HOME_ARG=""
BUILD_DIR="build/manual"
SKIP_TESTS=0

usage() {
  cat <<'EOF'
Usage: ./build.sh [--idea-home PATH] [--build-dir PATH] [--skip-tests]

Options:
  --idea-home PATH  IntelliJ IDEA installation directory.
  --build-dir PATH  Build output directory. Default: build/manual
  --skip-tests      Compile and package without compiling/running test runners.
  -h, --help        Show this help.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --idea-home)
      IDEA_HOME_ARG="${2:-}"
      shift 2
      ;;
    --build-dir)
      BUILD_DIR="${2:-}"
      shift 2
      ;;
    --skip-tests)
      SKIP_TESTS=1
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Required command was not found on PATH: $1" >&2
    exit 1
  fi
}

resolve_idea_home() {
  if [[ -n "$IDEA_HOME_ARG" && -d "$IDEA_HOME_ARG" ]]; then
    cd "$IDEA_HOME_ARG" && pwd
    return
  fi

  if [[ -n "${IDEA_HOME:-}" && -d "$IDEA_HOME" ]]; then
    cd "$IDEA_HOME" && pwd
    return
  fi

  local candidates=(
    "/Applications/IntelliJ IDEA CE_2022_3_3.app/Contents"
    "/Applications/IntelliJ IDEA CE_2024_1_5.app/Contents"
    "/Applications/IntelliJ IDEA.app/Contents"
    "$HOME/Applications/IntelliJ IDEA CE_2022_3_3.app/Contents"
    "$HOME/Applications/IntelliJ IDEA.app/Contents"
  )

  local candidate
  for candidate in "${candidates[@]}"; do
    if [[ -d "$candidate" ]]; then
      cd "$candidate" && pwd
      return
    fi
  done

  echo "IntelliJ IDEA home was not found. Pass --idea-home or set IDEA_HOME." >&2
  exit 1
}

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

require_command javac
require_command jar
require_command zip

RESOLVED_IDEA_HOME="$(resolve_idea_home)"
IDEA_LIB="$RESOLVED_IDEA_HOME/lib"
if [[ ! -d "$IDEA_LIB" ]]; then
  echo "IntelliJ IDEA lib directory was not found: $IDEA_LIB" >&2
  exit 1
fi

MAIN_CLASSES="$BUILD_DIR/classes"
TEST_CLASSES="$BUILD_DIR/test-classes"
PLUGIN_ROOT="$BUILD_DIR/tfs-remake"
PLUGIN_LIB="$PLUGIN_ROOT/lib"
SOURCES_FILE="$BUILD_DIR/sources-main.txt"
TEST_SOURCES_FILE="$BUILD_DIR/sources-test.txt"
PLUGIN_JAR="$PLUGIN_LIB/tfs-remake.jar"
PLUGIN_ZIP="$BUILD_DIR/tfs-remake.zip"
CLASSPATH="$IDEA_LIB/*:lib/*"

rm -rf "$BUILD_DIR"
mkdir -p "$MAIN_CLASSES" "$TEST_CLASSES" "$PLUGIN_LIB"

echo "Using IntelliJ IDEA home: $RESOLVED_IDEA_HOME"
echo "Compiling plugin sources..."
find src/main/java -name '*.java' | sort > "$SOURCES_FILE"
javac --release 11 -cp "$CLASSPATH" -d "$MAIN_CLASSES" @"$SOURCES_FILE"

echo "Copying plugin resources..."
cp -R src/main/resources/. "$MAIN_CLASSES/"

echo "Creating plugin jar..."
jar cf "$PLUGIN_JAR" -C "$MAIN_CLASSES" .
cp lib/*.jar "$PLUGIN_LIB/"

if [[ "$SKIP_TESTS" -eq 0 ]]; then
  echo "Compiling test runners..."
  find src/test/java -name '*.java' | sort > "$TEST_SOURCES_FILE"
  javac --release 11 -cp "$MAIN_CLASSES:$CLASSPATH" -d "$TEST_CLASSES" @"$TEST_SOURCES_FILE"

  echo "Running smoke test runners..."
  RUNNER_CLASSPATH="$TEST_CLASSES:$MAIN_CLASSES:$CLASSPATH"
  java -cp "$RUNNER_CLASSPATH" org.jetbrains.tfsIntegration.core.tfs.WorkstationSourceOwnedCacheTestRunner
  java -cp "$RUNNER_CLASSPATH" org.jetbrains.tfsIntegration.core.RestTfvcCheckinMappingSourceTestRunner
  java -cp "$RUNNER_CLASSPATH" org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingStatusTestRunner
fi

echo "Creating plugin ZIP..."
(
  cd "$BUILD_DIR"
  rm -f "tfs-remake.zip"
  zip -qr "tfs-remake.zip" "tfs-remake"
)

echo "Build completed: $PLUGIN_ZIP"
