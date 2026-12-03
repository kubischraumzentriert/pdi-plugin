#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/../.." && pwd)"
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
kettle_home="${KETTLE_HOME:-$workspace_dir/work/pdi-home}"
metastore_dir="${PENTAHO_METASTORE_FOLDER:-$kettle_home/metastore}"
pan="$pdi_home/pan.sh"
endpoint="${OPCUA_TEST_ENDPOINT:-opc.tcp://127.0.0.1:4841/wii/}"
pan_case_timeout="${PAN_CASE_TIMEOUT:-300s}"

mkdir -p "$workspace_dir/work/pdi-transformations"
test_dir="$(mktemp -d "$workspace_dir/work/pdi-transformations/opcua-regression.XXXXXX")"

if [[ ! -x "$pan" || ! -x "$java_home/bin/java" ]]; then
  echo "PDI Pan or JDK 11 not found. Set PDI_HOME and PDI_JAVA_HOME." >&2
  exit 1
fi
if ! command -v setsid >/dev/null 2>&1; then
  echo "setsid is required for the unlimited-count regression." >&2
  exit 1
fi
if ! command -v timeout >/dev/null 2>&1; then
  echo "timeout is required to bound finite Pan regression cases." >&2
  exit 1
fi

export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$metastore_dir"
mkdir -p "$kettle_home" "$metastore_dir"

run_case() {
  local case_name="$1" ktr="$2" expected_cycles="$3" mode="$4"
  local count="$5" deadband="$6" interval="${7:-100}" check_unique="${8:-false}"
  local output_base="$test_dir/$case_name" log="$test_dir/$case_name.log"

  if ! timeout "$pan_case_timeout" "$pan" -file="$ktr" -level=Basic \
      -param:OPCUA_TEST_COUNT="$count" \
      -param:OPCUA_TEST_ENDPOINT="$endpoint" \
      -param:OPCUA_TEST_DEADBAND="$deadband" \
      -param:OPCUA_TEST_INTERVAL="$interval" \
      -param:OPCUA_TEST_OUTPUT="$output_base" >"$log" 2>&1; then
    cat "$log" >&2
    echo "Pan regression case failed: $case_name" >&2
    return 1
  fi
  if ! grep -Fq "OPC UA read completed after $expected_cycles $mode" "$log"; then
    cat "$log" >&2
    echo "Expected completion count was not found for case: $case_name" >&2
    return 1
  fi
  if ! grep -Fq 'batch read=false' "$log"; then
    cat "$log" >&2
    echo "Expected default/trigger batch-read behavior was not found for case: $case_name" >&2
    return 1
  fi

  python3 - "$output_base.csv" "$expected_cycles" "$check_unique" <<'PY'
import csv
import sys

path, count_text, check_unique = sys.argv[1:]
cycles = int(count_text)
with open(path, newline="", encoding="utf-8") as source:
    rows = list(csv.DictReader(source, delimiter=";"))

assert len(rows) == cycles * 2, f"expected {cycles * 2} rows, got {len(rows)}"
for row in rows:
    assert row["value_type"], f"missing OPC UA type for {row['node_id']}"
    assert row["value_native"], f"missing native value for {row['node_id']}"
    assert row["source_time"], f"missing typed source timestamp for {row['node_id']}"
groups = {}
for row in rows:
    groups.setdefault(row["capture_id"], []).append(row["node_id"])
expected = {str(cycle): ["Sequence", "AccelX"] for cycle in range(1, cycles + 1)}
assert groups == expected, f"capture_id grouping mismatch: {groups!r}"
if check_unique == "true":
    sequences = [next(row["value"] for row in rows if row["node_id"] == "Sequence"
                      and row["capture_id"] == str(cycle))
                 for cycle in range(1, cycles + 1)]
    assert len(set(sequences)) == cycles, f"repeated trigger notification values: {sequences!r}"
PY

  echo "PASS $case_name: $expected_cycles cycles, two rows per capture_id"
}

run_case trigger-no-deadband "$repo_dir/src/test/resources/pdi/opcua-trigger-regression.ktr" \
  3 "trigger capture(s)" 3 0
run_case trigger-absolute-deadband "$repo_dir/src/test/resources/pdi/opcua-trigger-regression.ktr" \
  3 "trigger capture(s)" 3 0.5
run_case trigger-batched-5s "$repo_dir/src/test/resources/pdi/opcua-trigger-regression.ktr" \
  3 "trigger capture(s)" 3 0 5000 true
run_case polling-regression "$repo_dir/src/test/resources/pdi/opcua-polling-regression.ktr" \
  2 "poll cycle(s)" 2 0

dynamic_output="$test_dir/dynamic-input"
dynamic_log="$test_dir/dynamic-input.log"
if ! timeout "$pan_case_timeout" "$pan" \
    -file="$repo_dir/src/test/resources/pdi/opcua-dynamic-input-regression.ktr" \
    -level=Basic \
    -param:OPCUA_TEST_ENDPOINT="$endpoint" \
    -param:OPCUA_TEST_OUTPUT="$dynamic_output" >"$dynamic_log" 2>&1; then
  cat "$dynamic_log" >&2
  echo "Pan regression case failed: dynamic-input" >&2
  exit 1
fi
if ! grep -Fq 'OPC UA dynamic input loaded 2 NodeId/namespace pair(s)' "$dynamic_log" \
    || ! grep -Fq 'batch read=true' "$dynamic_log" \
    || ! grep -Fq 'OPC UA read completed after 1 poll cycle(s)' "$dynamic_log"; then
  cat "$dynamic_log" >&2
  echo "Dynamic NodeId input was not loaded and completed as expected." >&2
  exit 1
fi
python3 - "$dynamic_output.csv" <<'PY'
import csv
import sys

with open(sys.argv[1], newline="", encoding="utf-8") as source:
    rows = list(csv.DictReader(source, delimiter=";"))
expected = {
    "Sequence": ("Remote-A", "UInt64"),
    "AccelX": ("Remote-B", "Double"),
}
assert len(rows) == len(expected), f"expected two input/output rows, got {len(rows)}"
for row in rows:
    node_id = row["opcua_node_id"]
    assert node_id in expected, f"unexpected OPC UA node {node_id!r}"
    asset, value_type = expected[node_id]
    assert row["asset"] == asset, f"input row context was not preserved for {node_id}"
    assert row["node_id"] == node_id, f"input NodeId was not passed through for {node_id}"
    assert row["namespace_uri"] == "urn:raspberry:wii-remote-adapter"
    assert row["opcua_value_type"] == value_type, f"unexpected type for {node_id}: {row['opcua_value_type']}"
    assert row["opcua_value_native"], f"native value missing for {node_id}"
    assert row["opcua_source_time"], f"typed timestamp missing for {node_id}"
    assert row["opcua_capture_id"] == "1", f"expected single capture for {node_id}"
PY
echo "PASS dynamic-input: resolved two NodeId/namespace pairs and preserved input context"

unlimited_log="$test_dir/trigger-unlimited.log"
unlimited_output="$test_dir/trigger-unlimited"
setsid "$pan" \
  -file="$repo_dir/src/test/resources/pdi/opcua-trigger-regression.ktr" \
  -level=Basic \
  -param:OPCUA_TEST_COUNT=0 \
  -param:OPCUA_TEST_ENDPOINT="$endpoint" \
  -param:OPCUA_TEST_DEADBAND=0 \
  -param:OPCUA_TEST_OUTPUT="$unlimited_output" >"$unlimited_log" 2>&1 &
unlimited_pid=$!
trap 'kill -TERM -- "-$unlimited_pid" 2>/dev/null || true' EXIT
config_loaded=false
for _ in $(seq 1 60); do
  if grep -Fq 'effective passes=unlimited captures' "$unlimited_log"; then
    config_loaded=true
    break
  fi
  if ! kill -0 "$unlimited_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$config_loaded" != true ]]; then
  cat "$unlimited_log" >&2
  echo "Pan did not load unlimited trigger count." >&2
  exit 1
fi
sleep 2
if grep -Fq 'OPC UA read completed after' "$unlimited_log" || ! kill -0 "$unlimited_pid" 2>/dev/null; then
  cat "$unlimited_log" >&2
  echo "Unlimited trigger count completed before the test stopped Pan." >&2
  exit 1
fi
kill -INT -- "-$unlimited_pid" 2>/dev/null || true
for _ in $(seq 1 10); do
  if ! kill -0 "$unlimited_pid" 2>/dev/null; then break; fi
  sleep 1
done
kill -TERM -- "-$unlimited_pid" 2>/dev/null || true
wait "$unlimited_pid" 2>/dev/null || true
trap - EXIT
echo "PASS trigger-unlimited: remained active until the regression stopped Pan"

echo "Pan regression suite passed. Logs and CSVs: $test_dir"
