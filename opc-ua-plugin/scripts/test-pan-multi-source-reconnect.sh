#!/usr/bin/env bash
set -euo pipefail

plugin_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
repo_parent="$(cd "$repo_dir/.." && pwd)"

if [[ -z "${PDI_HOME:-}" ]]; then
  if [[ -x "$repo_parent/pdi-runtime/data-integration/pan.sh" ]]; then
    export PDI_HOME="$repo_parent/pdi-runtime/data-integration"
  elif [[ -x "$repo_parent/work/pdi-runtime/data-integration/pan.sh" ]]; then
    export PDI_HOME="$repo_parent/work/pdi-runtime/data-integration"
  else
    echo "Set PDI_HOME to a PDI 9.4 data-integration directory." >&2
    exit 1
  fi
fi

if [[ -z "${PDI_JAVA_HOME:-}" ]]; then
  if [[ -x "$repo_parent/tools/java11/bin/java" ]]; then
    export PDI_JAVA_HOME="$repo_parent/tools/java11"
  elif [[ -x "$repo_parent/work/tools/java11/bin/java" ]]; then
    export PDI_JAVA_HOME="$repo_parent/work/tools/java11"
  else
    echo "Set PDI_JAVA_HOME to a Java 11 JDK." >&2
    exit 1
  fi
fi

if [[ -z "${OPCUA_TEST_SERVER_PYTHON:-}" ]]; then
  if [[ -x "$repo_dir/opc-ua-server/.venv/bin/python" ]]; then
    export OPCUA_TEST_SERVER_PYTHON="$repo_dir/opc-ua-server/.venv/bin/python"
  elif [[ -x "$repo_parent/opc_codesys_wiiremote/wii-remote-adapter/.venv/bin/python" ]]; then
    export OPCUA_TEST_SERVER_PYTHON="$repo_parent/opc_codesys_wiiremote/wii-remote-adapter/.venv/bin/python"
  elif [[ -x "$repo_parent/work/opc_codesys_wiiremote/wii-remote-adapter/.venv/bin/python" ]]; then
    export OPCUA_TEST_SERVER_PYTHON="$repo_parent/work/opc_codesys_wiiremote/wii-remote-adapter/.venv/bin/python"
  else
    echo "Set OPCUA_TEST_SERVER_PYTHON to a Python environment with asyncua installed." >&2
    exit 1
  fi
fi

exec "$OPCUA_TEST_SERVER_PYTHON" "$plugin_dir/scripts/test-pan-multi-source-reconnect.py"
