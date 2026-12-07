#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
repository_root="$(cd "$repo_dir/.." && pwd)"
workspace_dir="$(cd "$repository_root/.." && pwd)"
if [[ ! -d "$workspace_dir/work/pdi-runtime/data-integration" \
    && -d "$workspace_dir/../work/pdi-runtime/data-integration" ]]; then
  workspace_dir="$(cd "$workspace_dir/.." && pwd)"
fi
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
kettle_home="${KETTLE_HOME:-$workspace_dir/work/pdi-home}"
metastore_dir="${PENTAHO_METASTORE_FOLDER:-$kettle_home/metastore}"
pan="$pdi_home/pan.sh"
server_python="${OPCUA_TEST_SERVER_PYTHON:-$repository_root/opc-ua-server/.venv/bin/python}"
server_script="$repository_root/opc-ua-server/tests/support/opcua_read_diagnostics_server.py"
case_timeout="${PAN_CASE_TIMEOUT:-90s}"

if [[ ! -x "$pan" || ! -x "$java_home/bin/java" ]]; then
  echo "PDI Pan or JDK 11 not found. Set PDI_HOME and PDI_JAVA_HOME." >&2
  exit 1
fi
if [[ ! -x "$server_python" || ! -f "$server_script" ]]; then
  echo "The local asyncua test server is unavailable. Set OPCUA_TEST_SERVER_PYTHON." >&2
  exit 1
fi
plugin_version="$(python3 - "$repo_dir/pom.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
print(ET.parse(sys.argv[1]).getroot().findtext('{http://maven.apache.org/POM/4.0.0}version'))
PY
)"
installed_version="$(python3 - "$pdi_home/plugins/pdi-opcua-plugin/version.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
    print((root.findtext('version') or root.text or '').strip())
except (OSError, ET.ParseError):
    print('')
PY
)"
if [[ "$installed_version" != "$plugin_version" ]]; then
  echo "Installed plugin version '$installed_version' does not match '$plugin_version'. Build and install this version first." >&2
  exit 1
fi

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-read-diagnostics.XXXXXX")"
export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$test_dir/kettle-home"
export PENTAHO_METASTORE_FOLDER="$KETTLE_HOME/metastore"
mkdir -p "$KETTLE_HOME" "$PENTAHO_METASTORE_FOLDER"
port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(('127.0.0.1', 0))
    print(sock.getsockname()[1])
PY
)"
endpoint="opc.tcp://127.0.0.1:$port/pdi-test/"
server_pid=""
pan_pid=""
ready_file="$test_dir/server.ready"
server_log="$test_dir/server.log"

stop_server() {
  if [[ -n "$server_pid" ]] && kill -0 "$server_pid" 2>/dev/null; then
    kill -TERM "$server_pid" 2>/dev/null || true
    wait "$server_pid" 2>/dev/null || true
  fi
  server_pid=""
}
cleanup() {
  if [[ -n "$pan_pid" ]] && kill -0 -- "-$pan_pid" 2>/dev/null; then
    kill -TERM -- "-$pan_pid" 2>/dev/null || true
    wait "$pan_pid" 2>/dev/null || true
  fi
  stop_server
}
trap cleanup EXIT

start_server() {
  rm -f "$ready_file"
  "$server_python" -u "$server_script" --endpoint "$endpoint" --ready-file "$ready_file" \
    >>"$server_log" 2>&1 &
  server_pid=$!
  for _ in $(seq 1 30); do
    [[ -f "$ready_file" ]] && return 0
    if ! kill -0 "$server_pid" 2>/dev/null; then
      cat "$server_log" >&2
      echo "Diagnostics test server failed to start at $endpoint" >&2
      return 1
    fi
    sleep 1
  done
  cat "$server_log" >&2
  echo "Timed out waiting for diagnostics test server at $endpoint" >&2
  return 1
}

run_pan() {
  local fixture="$1" case_name="$2" log="$test_dir/$2.log"
  if ! timeout "$case_timeout" "$pan" \
      -file="$repo_dir/src/test/resources/pdi/$fixture" -level=Basic \
      -param:OPCUA_TEST_ENDPOINT="$endpoint" \
      -param:OPCUA_TEST_COUNT=1 \
      -param:OPCUA_TEST_DEADBAND=0 \
      -param:OPCUA_TEST_INTERVAL=100 \
      -param:OPCUA_TEST_OUTPUT="$test_dir/$case_name-main" \
      -param:OPCUA_TEST_ERROR_OUTPUT="$test_dir/$case_name-errors" >"$log" 2>&1; then
    cat "$log" >&2
    echo "Pan diagnostics case failed: $fixture" >&2
    return 1
  fi
  printf '%s\n' "$log"
}

start_server
if [[ "${OPCUA_DIAGNOSTICS_ONLY_RECONNECT:-0}" != "1" ]]; then
quality_log="$(run_pan opcua-read-quality-regression.ktr quality)"
dynamic_log="$(run_pan opcua-read-dynamic-quality-regression.ktr dynamic-quality)"
uncertain_log="$(run_pan opcua-read-uncertain-regression.ktr uncertain)"
trigger_log="$(run_pan opcua-read-trigger-quality-regression.ktr trigger-quality)"

python3 - "$test_dir" <<'PY'
import csv, pathlib, sys
root = pathlib.Path(sys.argv[1])
def rows(case, channel):
    with (root / f'{case}-{channel}.csv').open(newline='', encoding='utf-8') as stream:
        return list(csv.DictReader(stream, delimiter=';'))

main, errors = rows('quality', 'main'), rows('quality', 'errors')
assert [r['node_id'] for r in main] == ['Good', 'Uncertain'], main
assert int(main[0]['value']) == 17 and 'Good' in main[0]['status']
assert 'Uncertain' in main[1]['status']
assert [r['node_id'] for r in errors] == ['Bad'], errors
bad = errors[0]
assert 'Bad_OutOfRange' in bad['status'] and bad['source_timestamp'] and bad['capture_id'] == '1'
assert bad['event_type'] == 'MEASUREMENT_ERROR' and bad['event_code'] == 'OPCUA_BAD_STATUS'
assert bad['error_codes'] == 'OPCUA_BAD_STATUS' and bad['error_count'] == '1'

main, errors = rows('dynamic-quality', 'main'), rows('dynamic-quality', 'errors')
assert {r['asset'] for r in main} == {'GoodSource', 'UncertainSource'}, main
assert len(errors) == 1, errors
bad = errors[0]
assert (bad['asset'], bad['node_id'], bad['opcua_node_id']) == ('BadSource', 'Bad', 'Bad'), bad
assert 'Bad_OutOfRange' in bad['opcua_status']
assert bad['opcua_source_timestamp'] and bad['opcua_capture_id'] == '1'
assert bad['error_codes'] == 'OPCUA_BAD_STATUS'

main, errors = rows('uncertain', 'main'), rows('uncertain', 'errors')
assert [r['node_id'] for r in main] == ['Good'], main
assert {r['node_id'] for r in errors} == {'Bad', 'Uncertain'}, errors
uncertain = next(r for r in errors if r['node_id'] == 'Uncertain')
assert 'Uncertain_LastUsableValue' in uncertain['status']
assert uncertain['error_codes'] == 'OPCUA_UNCERTAIN_STATUS'

main, errors = rows('trigger-quality', 'main'), rows('trigger-quality', 'errors')
assert len(main) == 6 and len(errors) == 3, (main, errors)
assert {r['capture_id'] for r in main} == {'1', '2', '3'}
assert {r['capture_id'] for r in errors} == {'1', '2', '3'}
assert all(r['node_id'] in {'Good', 'Uncertain'} for r in main), main
assert all(r['node_id'] == 'Bad' and r['error_codes'] == 'OPCUA_BAD_STATUS' for r in errors), errors
PY
grep -Fq 'OPC UA read completed after 1 poll cycle(s)' "$quality_log"
grep -Fq 'batch read=true' "$quality_log"
grep -Fq 'OPC UA dynamic input loaded 3 NodeId/namespace pair(s)' "$dynamic_log"
grep -Fq 'OPC UA read completed after 3 trigger capture(s)' "$trigger_log"
echo "PASS quality routing: one-shot batch, dynamic input, and trigger captures preserve expected rows and counts"

missing_log="$test_dir/missing-error-path.log"
set +e
timeout "$case_timeout" "$pan" \
  -file="$repo_dir/src/test/resources/pdi/opcua-read-missing-error-path.ktr" \
  -level=Basic -param:OPCUA_TEST_ENDPOINT="$endpoint" >"$missing_log" 2>&1
missing_status=$?
set -e
if ! grep -Fq 'this step has no PDI error-handling target' "$missing_log"; then
  cat "$missing_log" >&2
  echo "Missing-error-path case did not report the required configuration message (exit $missing_status)." >&2
  exit 1
fi
echo "PASS missing error path: enabled routing fails clearly before reading measurements"
fi

reconnect_log="$test_dir/reconnect.log"
reconnect_output="$test_dir/reconnect"
setsid timeout "$case_timeout" "$pan" \
  -file="$repo_dir/src/test/resources/pdi/opcua-read-reconnect-gap-regression.ktr" \
  -level=Basic -param:OPCUA_TEST_ENDPOINT="$endpoint" \
  -param:OPCUA_TEST_OUTPUT="$reconnect_output-main" \
  -param:OPCUA_TEST_ERROR_OUTPUT="$reconnect_output-errors" >"$reconnect_log" 2>&1 &
pan_pid=$!
step_started=false
for _ in $(seq 1 60); do
  if grep -Fq 'OPC UA read config loaded' "$reconnect_log"; then
    step_started=true
    break
  fi
  if ! kill -0 "$pan_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$step_started" != true ]]; then
  cat "$reconnect_log" >&2
  echo "Reconnect Pan case did not initialize the Read step." >&2
  exit 1
fi
sleep 3.5
stop_server
sleep 4
start_server
set +e
wait "$pan_pid"
pan_status=$?
set -e
pan_pid=""
if [[ $pan_status -ne 0 ]]; then
  cat "$reconnect_log" >&2
  echo "Reconnect Pan case exited with status $pan_status." >&2
  exit 1
fi
python3 - "$reconnect_output-main.csv" "$reconnect_output-errors.csv" <<'PY'
import csv, sys
def rows(path):
    with open(path, newline='', encoding='utf-8') as stream:
        return list(csv.DictReader(stream, delimiter=';'))
measurements, events = rows(sys.argv[1]), rows(sys.argv[2])
assert len(measurements) == 5, f'poll count changed across reconnect: {len(measurements)}'
bad_rows = [r for r in events if r['error_codes'] == 'OPCUA_BAD_STATUS']
assert len(bad_rows) == 5 and all(r['node_id'] == 'Bad' for r in bad_rows), bad_rows
outages = [r for r in events if r['error_codes'] == 'OPCUA_GAP_CONNECTION_OUTAGE']
assert len(outages) == 1, outages
event = outages[0]
assert event['event_type'] == 'CAPTURE_GAP' and event['event_step_instance'] == 'OPC UA Read.0'
assert event['event_observed_at'] and event['observed_outage_start'] and event['observed_outage_end']
assert int(event['observed_outage_duration_ms']) > 0 and event['dropped_trigger_count'] == ''
assert not event['node_id'] and not event['value'] and not event['status']
assert 'completeness' in event['error_desc'].lower() and 'unknown' in event['error_desc'].lower()
PY
grep -Fq 'OPC UA connection restored after' "$reconnect_log"
grep -Fq 'OPC UA read completed after 5 poll cycle(s)' "$reconnect_log"
echo "PASS reconnect diagnostics: one observed outage, unknown loss count stays empty, all 5 polls complete"

stop_server
echo "OPC UA Read diagnostics Pan regressions passed. Logs and outputs: $test_dir"
