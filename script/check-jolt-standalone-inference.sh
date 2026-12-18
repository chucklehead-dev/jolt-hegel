#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
probe_root="$(mktemp -d "${TMPDIR:-/tmp}/hegel-inference.XXXXXXXX")"
echo "Standalone inference evidence retained at $probe_root"
mkdir -p "$probe_root/input" "$probe_root/output"
cp -R "$repo_root/test/standalone-inference/." "$probe_root/input/"

export JOLT_CACHE_DIR="$probe_root/cache"
export JOLT_GATEBOOT_BUILD_DIR="$probe_root/gateboot"
(
  cd "$probe_root/input"
  jolt build -m consumer.inference -o "$probe_root/output/inference-probe"
) >"$probe_root/build.log" 2>&1 || { tail -80 "$probe_root/build.log"; exit 1; }

# Prove the binary does not retain a source-tree dependency.
mv "$probe_root/input" "$probe_root/preserved-input"
(
  cd "$probe_root/output"
  unset CLASSPATH JOLT_PWD
  ./inference-probe
) >"$probe_root/run.log" 2>&1 || { cat "$probe_root/run.log"; exit 1; }
cat "$probe_root/run.log"
