#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
if [[ ! -d "$workspace_dir/work/pdi-runtime/data-integration" \
    && -d "$workspace_dir/../work/pdi-runtime/data-integration" ]]; then
  workspace_dir="$(cd "$workspace_dir/.." && pwd)"
fi
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
plugin_version="$(python3 - "$repo_dir/pom.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
print(root.findtext("{http://maven.apache.org/POM/4.0.0}version"))
PY
)"
archive="$repo_dir/target/pdi-opcua-plugin-$plugin_version.zip"
plugin_dir="$pdi_home/plugins/pdi-opcua-plugin"

if [[ ! -f "$archive" ]]; then
  echo "Plugin ZIP not found. Run scripts/build.sh first." >&2
  exit 1
fi
if [[ -z "$pdi_home" || "$pdi_home" == "/" ]]; then
  echo "Refusing to install with an empty or unsafe PDI_HOME." >&2
  exit 1
fi

if [[ ! -d "$pdi_home/lib" ]]; then
  echo "PDI installation not found under PDI_HOME=$pdi_home" >&2
  exit 1
fi

pdi_home="$(cd "$pdi_home" && pwd)"
if [[ "$pdi_home" == "/" ]]; then
  echo "Refusing to install into the filesystem root." >&2
  exit 1
fi

if [[ ! -f "$pdi_home/lib/kettle-core-9.4.0.0-343.jar" ]]; then
  echo "PDI 9.4.0.0-343 not found under PDI_HOME=$pdi_home" >&2
  exit 1
fi

plugins_dir="$pdi_home/plugins"
plugin_dir="$plugins_dir/pdi-opcua-plugin"
mkdir -p "$plugins_dir"
stage_dir="$(mktemp -d "$plugins_dir/.pdi-opcua-plugin-install.XXXXXX")"
backup_dir=""

cleanup() {
  if [[ -d "$stage_dir" ]]; then
    rmdir "$stage_dir" 2>/dev/null || true
  fi
}
trap cleanup EXIT

unzip -q "$archive" -d "$stage_dir"
staged_plugin="$stage_dir/pdi-opcua-plugin"
if [[ ! -d "$staged_plugin" ]]; then
  echo "Plugin ZIP does not contain pdi-opcua-plugin/." >&2
  exit 1
fi

if [[ -e "$plugin_dir" ]]; then
  backup_root="$pdi_home/plugin-backups"
  mkdir -p "$backup_root"
  backup_dir="$backup_root/pdi-opcua-plugin.backup-$(date +%Y%m%d%H%M%S)"
  if [[ -e "$backup_dir" ]]; then
    backup_dir="$backup_dir-$$"
  fi
  mv "$plugin_dir" "$backup_dir"
fi

if ! mv "$staged_plugin" "$plugin_dir"; then
  if [[ -n "$backup_dir" && -e "$backup_dir" && ! -e "$plugin_dir" ]]; then
    mv "$backup_dir" "$plugin_dir"
  fi
  echo "Could not install plugin; see backup at $backup_dir." >&2
  exit 1
fi

if [[ -n "$backup_dir" ]]; then
  echo "Previous plugin installation backed up to: $backup_dir"
fi
echo "Plugin installed to: $plugin_dir"
