#!/usr/bin/env bash
# Build server/target/clausewake.jar, which contains the program and the viewer.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
cd "$root"
scripts/web-packages.sh
(cd web && npm run --silent build)
"${MVN[@]}" -q package -DskipTests
echo "Built server/target/clausewake.jar"
