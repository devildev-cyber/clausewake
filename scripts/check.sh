#!/usr/bin/env bash
# Check everything, or only the named parts:
#
#   scripts/check.sh [java] [web] [generator] [benchmark] [browser]
#
#   java       formatting, warnings and tests of core/ and server/
#   web        formatting, types and unit tests of web/
#   generator  formatting, lint and tests of generator/   (Python)
#   benchmark  findings compared with the true answer     (Python)
#   browser    the viewer in a real browser               (Chrome, or see web/playwright.config.ts)
#
# JOBS sets how much runs at once (2). SEEDS sets the generated contracts of the benchmark (101-130).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
cd "$root"
export JOBS="${JOBS:-2}"
all=(java web generator benchmark browser)
parts=("$@")
((${#parts[@]})) || parts=("${all[@]}")
for part in "${parts[@]}"; do
  [[ " ${all[*]} " == *" $part "* ]] || { echo "There is no part \"$part\". Parts: ${all[*]}" >&2; exit 2; }
done
wanted() { [[ " ${parts[*]} " == *" $1 "* ]]; }

java_part() { "${MVN[@]}" -q spotless:check test && echo "$(count_java_tests) tests passed"; }
count_java_tests() { awk '/^Tests run:/ { sum += $3 } END { print sum }' {core,server}/target/surefire-reports/*.txt; }
web_part() { scripts/web-packages.sh && cd web && npm run --silent lint && npm test --silent; }
generator_part() {
  cd generator && "$PYTHON" -m ruff format --check . && "$PYTHON" -m ruff check . && "$PYTHON" -m unittest
}
benchmark_part() {
  cd generator && "$PYTHON" benchmark.py --jar "$root/server/target/clausewake.jar" --jobs "$JOBS" \
    --seeds "${SEEDS:-101-130}" --least-found 0.93 --most-false 0.12 --most-certain-false 0
}
browser_part() { cd web && npm run --silent e2e; }

logs="$(mktemp -d)"
trap 'rm -rf "$logs"' EXIT
failed=()
# finish NAME PROCESS: wait for a part and print what it said.
finish() {
  local result="passed"
  wait "$2" || { result="FAILED"; failed+=("$1"); }
  echo "== $1: $result"
  sed 's/^/   /' "$logs/$1"
}
start() { "$1_part" > "$logs/$1" 2>&1 & }

# The Java part is as long as the other two together.
if wanted java; then start java; java_process=$!; fi
if wanted web; then start web; finish web $!; fi
if wanted generator; then start generator; finish generator $!; fi
if wanted java; then finish java "$java_process"; fi

if ((${#failed[@]} == 0)) && { wanted benchmark || wanted browser; }; then
  scripts/build.sh
  # One after the other: each of them already uses JOBS processes.
  if wanted benchmark; then start benchmark; finish benchmark $!; fi
  if wanted browser; then start browser; finish browser $!; fi
fi

if ((${#failed[@]})); then
  echo "Failed: ${failed[*]}" >&2
  exit 1
fi
echo "Checked: ${parts[*]} (${SECONDS} s)"
