#!/usr/bin/env bash
set -euo pipefail

plugin_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
if [[ ! -d "$workspace_dir/work/pdi-runtime/data-integration" \
    && -d "$workspace_dir/../work/pdi-runtime/data-integration" ]]; then
  workspace_dir="$(cd "$workspace_dir/.." && pwd)"
fi
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
pan="$pdi_home/pan.sh"
endpoint="${OPCUA_ANALYZE_ENDPOINT:-opc.tcp://127.0.0.1:4841/wii/}"
expected_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$plugin_dir/pom.xml" | head -n 1)"
installed_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' \
  "$pdi_home/plugins/pdi-opcua-plugin/version.xml" 2>/dev/null | head -n 1)"
if [[ ! -x "$pan" || ! -x "$java_home/bin/java" ]]; then
  echo "Pan or JDK 11 missing; set PDI_HOME and PDI_JAVA_HOME." >&2
  exit 1
fi
if [[ "$installed_version" != "$expected_version" ]]; then
  echo "Install plugin $expected_version first; PDI has ${installed_version:-no plugin}." >&2
  exit 1
fi
python3 - "$endpoint" <<'PY'
import socket, sys, urllib.parse
endpoint = urllib.parse.urlparse(sys.argv[1])
try:
    with socket.create_connection((endpoint.hostname, endpoint.port or 4840), timeout=1):
        pass
except OSError as error:
    raise SystemExit(f"OPC UA simulator is not reachable at {sys.argv[1]}: {error}")
PY

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-analyze.XXXXXX")"
kettle_home="$test_dir/kettle-home"
mkdir -p "$kettle_home/.kettle" "$kettle_home/metastore"
export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$kettle_home/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms256m -Xmx1024m -Duser.home=$kettle_home"

run_case() {
  local name="$1" fixture="$2" node_limit="$3" duration="$4"
  local output_base="$test_dir/$name" log="$test_dir/$name-pan.log"
  if ! "$pan" -file="$plugin_dir/src/test/resources/pdi/$fixture" -level=Basic \
      -param:OPCUA_ANALYZE_ENDPOINT="$endpoint" \
      -param:OPCUA_ANALYZE_OUTPUT="$output_base" \
      -param:OPCUA_ANALYZE_MAX_NODES="$node_limit" \
      -param:OPCUA_ANALYZE_DURATION_MS="$duration" >"$log" 2>&1; then
    cat "$log" >&2
    return 1
  fi
  local json_file
  json_file="$(find "$test_dir" -maxdepth 1 -type f -name "$name*.js" -print -quit)"
  if [[ -z "$json_file" ]]; then
    cat "$log" >&2
    echo "Pan succeeded but JSON Output produced no $name*.js file." >&2
    return 1
  fi
  python3 - "$name" "$json_file" <<'PY'
import json, pathlib, sys
name, path = sys.argv[1], pathlib.Path(sys.argv[2])
payload = json.loads(path.read_text(encoding="utf-8"))
rows = payload.get("data")
if not isinstance(rows, list) or not rows:
    raise SystemExit(f"{name}: expected non-empty JSON data array in {path}")
if name == "inventory":
    variables = [r for r in rows if r.get("browse_name") == "Sequence"]
    if not variables:
        raise SystemExit("inventory: expected Sequence from the WiiRemote hierarchy")
    row = variables[0]
    if row.get("data_type") != "UInt64" or row.get("node_class") != "Variable":
        raise SystemExit(f"inventory: unexpected Sequence metadata: {row}")
    if row.get("read_test") != "READABLE" or row.get("expected_type") != "UInt64":
        raise SystemExit(f"inventory: expected successful UInt64 read test, got {row}")
    if "quality=good" not in row.get("last_status", ""):
        raise SystemExit(f"inventory: expected raw OPC UA Good status, got {row}")
    if row.get("scan_complete") is not True or not row.get("browse_path", "").endswith("WiiRemote/Sequence"):
        raise SystemExit(f"inventory: expected complete hierarchy path, got {row}")
    mismatches = [r for r in rows if r.get("browse_name") == "AdapterId"]
    if not mismatches or mismatches[0].get("read_test") != "TYPE_MISMATCH":
        raise SystemExit("inventory: expected AdapterId String to mismatch the UInt64 expected type")
elif name == "inventory-limit":
    if len(rows) != 4:
        raise SystemExit(f"inventory-limit: expected four visible partial rows, got {len(rows)}")
    if any(r.get("scan_complete") is not False or r.get("analysis_status") != "LIMIT_NODE_COUNT" for r in rows):
        raise SystemExit(f"inventory-limit: partial rows are not marked with the node limit: {rows}")
elif name == "activity":
    by_name = {r.get("browse_name"): r for r in rows}
    if not {"Sequence", "AdapterId"}.issubset(by_name):
        raise SystemExit(f"activity: expected Sequence and AdapterId rows, got {list(by_name)}")
    sequence, constant = by_name["Sequence"], by_name["AdapterId"]
    if int(sequence.get("value_changes", 0)) < 1:
        raise SystemExit(f"activity: simulator Sequence did not change: {sequence}")
    if int(constant.get("value_changes", -1)) != 0 or constant.get("analysis_result") != "UNCHANGED_IN_WINDOW":
        raise SystemExit(f"activity: constant AdapterId was not marked unchanged: {constant}")
    if int(sequence.get("sample_count", 0)) < 2 or int(sequence.get("observation_duration_ms", 0)) < 1000:
        raise SystemExit(f"activity: observation duration or sample count is too small: {sequence}")
else:
    raise SystemExit(f"Unknown test case {name}")
print(f"PASS {name}: {len(rows)} JSON row(s); content checked at {path}")
PY
}

run_case inventory opcua-analyze-inventory.ktr 1000 1500
run_case inventory-limit opcua-analyze-inventory.ktr 4 1500
run_case activity opcua-analyze-activity.ktr 1000 1500
echo "Pan Analyze regressions passed. Logs and JSON are in $test_dir"
