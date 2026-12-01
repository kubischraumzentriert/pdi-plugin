#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
pdi_home="$workspace_dir/work/pdi-runtime/data-integration"
archive="$repo_dir/target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip"
plugin_dir="$pdi_home/plugins/pdi-opcua-plugin"

if [[ ! -f "$archive" ]]; then
  echo "Plugin ZIP not found. Run scripts/build.sh first." >&2
  exit 1
fi
mkdir -p "$pdi_home/plugins"
rm -rf "$plugin_dir"
unzip -o "$archive" -d "$pdi_home/plugins"
