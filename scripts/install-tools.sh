#!/usr/bin/env bash
# Install the pinned JDK, Maven, Node.js and Python packages into .tools (project-local).
# Not needed where Java 21, Maven, Node 22 and Python 3.12+ already exist: see "Building" in README.md.
set -euo pipefail
unset VIRTUAL_ENV

JDK_BUILD="jdk-21.0.13.1%2B2"
JDK_FILE="21.0.13.1_2"
MAVEN_VERSION="3.9.16"
NODE_VERSION="v22.24.0"

case "$(uname -s)-$(uname -m)" in
  Linux-x86_64)
    jdk_arch="x64"
    jdk_sha256="bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e"
    node_arch="linux-x64"
    node_sha256="d97f6cf3dcda8aac8401ffc168b0e6b6debb387a10816752e40e4bc88de33fa2" ;;
  Linux-aarch64)
    jdk_arch="aarch64"
    jdk_sha256="8c72816a6b308842d5ed1f13e5826b69c567da4784f7238d7e800efa71fe54b1"
    node_arch="linux-arm64"
    node_sha256="2c80687029b236cb3db838be270e061391b6cee0bf32ac9aa303a3f15c405152" ;;
  *) echo "unsupported platform: $(uname -s)-$(uname -m)" >&2; exit 2 ;;
esac
maven_sha512="831a8591fe20c8243b1dbe7d71e3244f31d1665b0804b2e825e38cbbe5ce0cafb8338851f90780735568773e0a6cd07bbec107cda0b896b008b861075358b6f6"

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
tools="$root/.tools"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tools"
export XDG_CACHE_HOME="$tools/cache" # for pip and uv

# fetch NAME URL SHA_COMMAND CHECKSUM: download, verify and unpack into .tools/NAME.
fetch() {
  local name="$1" url="$2" sum="$3" expected="$4"
  if [[ -f "$tools/$name/.checksum" && "$(cat "$tools/$name/.checksum")" == "$expected" ]]; then
    echo "$name is up to date"
    return
  fi
  echo "Downloading $name"
  curl -fsSL --proto '=https' "$url" -o "$tmp/$name.archive"
  echo "$expected  $tmp/$name.archive" | "$sum" --check --quiet
  mkdir "$tmp/$name"
  tar -xf "$tmp/$name.archive" -C "$tmp/$name" --strip-components=1
  echo "$expected" > "$tmp/$name/.checksum"
  rm -rf "${tools:?}/$name"
  mv "$tmp/$name" "$tools/$name"
}

fetch jdk "https://github.com/adoptium/temurin21-binaries/releases/download/$JDK_BUILD/OpenJDK21U-jdk_${jdk_arch}_linux_hotspot_$JDK_FILE.tar.gz" sha256sum "$jdk_sha256"
fetch maven "https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.tar.gz" sha512sum "$maven_sha512"
fetch node "https://nodejs.org/dist/$NODE_VERSION/node-$NODE_VERSION-$node_arch.tar.xz" sha256sum "$node_sha256"

if [[ ! -x "$tools/python/bin/python" ]]; then
  if command -v uv > /dev/null; then
    uv venv --quiet --seed --python 3.12 "$tools/python"
  else
    python3 -m venv "$tools/python"
  fi
fi
"$tools/python/bin/python" -m pip install --quiet --disable-pip-version-check \
  --require-hashes -r "$root/generator/requirements.txt"
echo "Tools are ready in .tools"
