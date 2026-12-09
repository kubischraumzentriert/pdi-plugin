#!/usr/bin/env bash
set -euo pipefail

plugin_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
maven="${MAVEN_BIN:-$workspace_dir/work/tools/maven/bin/mvn}"
local_repo="${PDI_MAVEN_REPO:-$workspace_dir/work/m2}"
pan="$pdi_home/pan.sh"
server_dir="$repo_dir/opc-ua-server"
server_python="${OPCUA_SERVER_PYTHON:-$server_dir/.venv/bin/python}"
server_executable="$server_dir/.venv/bin/wii-remote-adapter"
fixture="$plugin_dir/src/test/resources/pdi/opcua-multi-source-diagnostics.ktr"
source_a_override="${OPCUA_SOURCE_A_ENDPOINT:-}"
source_b="${OPCUA_SOURCE_B_ENDPOINT:-opc.tcp://127.0.0.1:4841/wii/}"
scenario="${1:-source-a-stale}"
case "$scenario" in
  source-a-stale) test_method="pdiMultiSourceGatewayPublishesIndependentValuesAndDiagnostics" ;;
  both-silent) test_method="pdiMultiSourceGatewayMarksBothSilentSourcesStale" ;;
  stale-then-b-resumes) test_method="pdiMultiSourceGatewayRefreshesOnlySourceBAfterBothBecomeStale" ;;
  *) echo "Unknown scenario '$scenario'. Use source-a-stale, both-silent, or stale-then-b-resumes." >&2; exit 2 ;;
esac

if [[ ! -x "$pan" || ! -x "$java_home/bin/java" || ! -x "$maven" ]]; then
  echo "Pan, JDK 11, or Maven missing. Set PDI_HOME, PDI_JAVA_HOME, MAVEN_BIN." >&2
  exit 1
fi
if [[ ! -x "$server_python" || ! -x "$server_executable" ]]; then
  echo "The versioned opc-ua-server/.venv is required for the temporary SourceA simulator." >&2
  exit 1
fi
plugin_install="$pdi_home/plugins/pdi-opcua-plugin"
expected_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$plugin_dir/pom.xml" | head -n 1)"
installed_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$plugin_install/version.xml" 2>/dev/null | head -n 1)"
if [[ "$installed_version" != "$expected_version" ]]; then
  echo "Install plugin $expected_version first; PDI has ${installed_version:-no plugin}." >&2
  exit 1
fi

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-multi-source.XXXXXX")"
kettle_home="$test_dir/kettle-home"
mkdir -p "$kettle_home/.kettle" "$kettle_home/metastore"
source_a_port="${OPCUA_SOURCE_A_TEST_PORT:-}"
if [[ -z "$source_a_override" ]]; then
  if [[ -z "$source_a_port" ]]; then
    source_a_port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(("127.0.0.1", 0))
    print(sock.getsockname()[1])
PY
)"
  else
    python3 - "$source_a_port" <<'PY'
import socket, sys
with socket.socket() as sock:
    try: sock.bind(("127.0.0.1", int(sys.argv[1])))
    except OSError as error: raise SystemExit(f"SourceA test port {sys.argv[1]} is already in use: {error}")
PY
  fi
fi
gateway_port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(("127.0.0.1", 0))
    print(sock.getsockname()[1])
PY
)"
source_a="${source_a_override:-opc.tcp://127.0.0.1:$source_a_port/wii/}"
gateway="opc.tcp://127.0.0.1:$gateway_port/multi-source/"
source_config="$test_dir/source-a.toml"
runtime_ktr="$test_dir/opcua-multi-source-diagnostics.ktr"
pan_log="$test_dir/pan.log"
if [[ -z "$source_a_override" ]]; then
python3 - "$server_dir/config.pdi-test.toml" "$source_config" "$source_a_port" <<'PY'
import pathlib, sys
source = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
source = source.replace("opc.tcp://127.0.0.1:4841/wii/", f"opc.tcp://127.0.0.1:{sys.argv[3]}/wii/")
pathlib.Path(sys.argv[2]).write_text(source, encoding="utf-8")
PY
fi
cp "$fixture" "$runtime_ktr"
python3 - "$runtime_ktr" "$source_a" "$source_b" "$gateway_port" "$scenario" <<'PY'
import pathlib, sys
path = pathlib.Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
text = text.replace("${OPCUA_SOURCE_A_ENDPOINT}", sys.argv[2])
text = text.replace("${OPCUA_SOURCE_B_ENDPOINT}", sys.argv[3])
text = text.replace("${OPCUA_GATEWAY_PORT}", sys.argv[4])
if sys.argv[5] == "source-a-stale":
    # Let SourceA finish a short poll burst while SourceB remains live.
    text = text.replace("<pollCount>0</pollCount>", "<pollCount>5</pollCount>", 1)
elif sys.argv[5] == "both-silent":
    # Keep both Read steps connected but idle between their initial and next polls.
    text = text.replace("<pollingIntervalMs>100</pollingIntervalMs>", "<pollingIntervalMs>6000</pollingIntervalMs>")
    text = text.replace("<maxAgeMs>2000</maxAgeMs>", "<maxAgeMs>1000</maxAgeMs>")
    text = text.replace("<maxAgeMs>0</maxAgeMs>", "<maxAgeMs>1000</maxAgeMs>")
else:
    # A delivers once and stays silent. B polls slowly enough for both sources
    # to become STALE before its next row, then resumes while A remains silent.
    text = text.replace("<pollCount>0</pollCount>", "<pollCount>1</pollCount>", 1)
    text = text.replace("<pollingIntervalMs>100</pollingIntervalMs>", "<pollingIntervalMs>12000</pollingIntervalMs>")
    text = text.replace("<maxAgeMs>2000</maxAgeMs>", "<maxAgeMs>8000</maxAgeMs>")
    text = text.replace("<maxAgeMs>0</maxAgeMs>", "<maxAgeMs>8000</maxAgeMs>")
path.write_text(text, encoding="utf-8")
PY

export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$kettle_home/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms256m -Xmx1024m -Duser.home=$kettle_home"
export OPCUA_SERVER_STEP_TEST_ENDPOINT="$gateway"
export OPCUA_SOURCE_A_ENDPOINT="$source_a"
export OPCUA_SOURCE_B_ENDPOINT="$source_b"

source_a_pid=""
pan_pid=""
cleanup() {
  if [[ -n "$pan_pid" ]] && kill -0 "$pan_pid" 2>/dev/null; then
    kill "$pan_pid" 2>/dev/null || true
    wait "$pan_pid" 2>/dev/null || true
  fi
  if [[ -n "$source_a_pid" ]] && kill -0 "$source_a_pid" 2>/dev/null; then
    kill "$source_a_pid" 2>/dev/null || true
    wait "$source_a_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT

if [[ -z "$source_a_override" ]]; then
  cd "$server_dir"
  "$server_executable" --config "$source_config" >"$test_dir/source-a.log" 2>&1 &
  source_a_pid=$!
  for _ in $(seq 1 120); do
    if "$server_python" - "$source_a_port" <<'PY'
import socket, sys
try:
    with socket.create_connection(("127.0.0.1", int(sys.argv[1])), timeout=.2): pass
except OSError: raise SystemExit(1)
PY
    then break; fi
    if ! kill -0 "$source_a_pid" 2>/dev/null; then cat "$test_dir/source-a.log" >&2; exit 1; fi
    sleep .5
  done
  "$server_python" - "$source_a_port" <<'PY'
import socket, sys
with socket.create_connection(("127.0.0.1", int(sys.argv[1])), timeout=1): pass
PY
fi

cd "$workspace_dir"
"$pan" -file="$runtime_ktr" -level=Basic >"$pan_log" 2>&1 &
pan_pid=$!
ready=0
for _ in $(seq 1 120); do
  if grep -Fq "OPC UA Server started at opc.tcp://127.0.0.1:$gateway_port/multi-source/" "$pan_log"; then ready=1; break; fi
  if ! kill -0 "$pan_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$ready" != 1 ]]; then cat "$pan_log" >&2; exit 1; fi

JAVA_HOME="$java_home" "$maven" -f "$plugin_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" \
  -Dtest="OpcUaServerRuntimeIntegrationTest#$test_method" test

if [[ "$scenario" == "both-silent" ]]; then
  echo "PASS Pan multi-source idle: both connected sources became STALE independently before their next polling cycle."
elif [[ "$scenario" == "stale-then-b-resumes" ]]; then
  echo "PASS Pan freshness resume: both sources became STALE, then only SourceB resumed and stayed FRESH while SourceA remained STALE."
else
  echo "PASS Pan multi-source: SourceA AccelX -> TemperatureA became STALE after its finite polling burst; SourceB Sequence -> SequenceB continued updating. No source was forcibly stopped."
fi
