#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
if [[ ! -d "$workspace_dir/work/pdi-runtime/data-integration" \
    && -d "$workspace_dir/../work/pdi-runtime/data-integration" ]]; then
  workspace_dir="$(cd "$workspace_dir/.." && pwd)"
fi
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
archive="$repo_dir/target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip"
plugin_dir="$pdi_home/plugins/pdi-opcua-plugin"

if [[ ! -f "$archive" ]]; then
  echo "Plugin ZIP not found. Run scripts/build.sh first." >&2
  exit 1
fi
if [[ ! -d "$pdi_home/lib" ]]; then
  echo "PDI installation not found under PDI_HOME=$pdi_home" >&2
  exit 1
fi
if [[ -z "$pdi_home" || "$pdi_home" == "/" ]]; then
  echo "Refusing to install with an empty or unsafe PDI_HOME." >&2
  exit 1
fi
mkdir -p "$pdi_home/plugins"
rm -rf "$plugin_dir"
unzip -o "$archive" -d "$pdi_home/plugins"
