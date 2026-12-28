# Source this file: put the project's tools first on PATH and keep every cache inside .tools.
# Falls back to the tools already installed on the computer.
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
tools="$root/.tools"
unset VIRTUAL_ENV
if [[ -x "$tools/jdk/bin/java" ]]; then
  export JAVA_HOME="$tools/jdk"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
[[ -x "$tools/maven/bin/mvn" ]] && export PATH="$tools/maven/bin:$PATH"
[[ -x "$tools/node/bin/node" ]] && export PATH="$tools/node/bin:$PATH"
PYTHON="python3"
[[ -x "$tools/python/bin/python" ]] && PYTHON="$tools/python/bin/python"
export PYTHON PYTHONDONTWRITEBYTECODE=1
export npm_config_cache="$tools/cache/npm" npm_config_update_notifier=false
export XDG_CACHE_HOME="$tools/cache"
mkdir -p "$tools/cache"
# A downloaded Maven gets its own repository; an installed one keeps its settings and mirror.
MVN=(mvn --batch-mode --no-transfer-progress)
[[ -x "$tools/maven/bin/mvn" ]] && MVN+=("-Dmaven.repo.local=$tools/cache/maven")
