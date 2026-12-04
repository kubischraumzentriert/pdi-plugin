#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/../.." && pwd)"
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
maven="${MAVEN_BIN:-$workspace_dir/work/tools/maven/bin/mvn}"
local_repo="${PDI_MAVEN_REPO:-$workspace_dir/work/m2}"
pan="$pdi_home/pan.sh"
fixture="$repo_dir/src/test/resources/pdi/opcua-gateway-read-to-server.ktr"
source_endpoint="${OPCUA_TEST_ENDPOINT:-}"
server_data_type="${OPCUA_SERVER_TEST_DATA_TYPE:-UInt64}"
value_field="${OPCUA_SERVER_TEST_VALUE_FIELD:-value_native}"
integration_test="${OPCUA_GATEWAY_INTEGRATION_TEST:-pdiGatewayReadsSimulatorRowsAndPublishesTheMappedValue}"

if [[ -z "$source_endpoint" ]]; then
  echo "Set OPCUA_TEST_ENDPOINT to a running anonymous OPC UA simulator." >&2
  exit 1
fi
if [[ ! -x "$maven" ]]; then maven="$(command -v mvn || true)"; fi
if [[ ! -x "$pan" || ! -x "$java_home/bin/java" || ! -x "$maven" ]]; then
  echo "Pan, JDK 11, or Maven not found. Set PDI_HOME, PDI_JAVA_HOME, and MAVEN_BIN." >&2
  exit 1
fi
pdi_home="$(cd "$pdi_home" && pwd)"
java_home="$(cd "$java_home" && pwd)"
if [[ "$maven" == */* ]]; then
  maven="$(cd "$(dirname "$maven")" && pwd)/$(basename "$maven")"
fi
plugin_dir="$pdi_home/plugins/pdi-opcua-plugin"
if [[ ! -d "$plugin_dir" ]]; then
  echo "Install the built plugin ZIP into PDI_HOME before running this Pan regression." >&2
  exit 1
fi
expected_version="$(python3 - "$repo_dir/pom.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
print(root.findtext("{http://maven.apache.org/POM/4.0.0}version"))
PY
)"
installed_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$plugin_dir/version.xml" | head -n 1)"
if [[ "$installed_version" != "$expected_version" ]]; then
  echo "Pan regression needs plugin $expected_version, but PDI has $installed_version. Build and install the ZIP first." >&2
  exit 1
fi

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-gateway.XXXXXX")"
kettle_home="$test_dir/kettle-home"
mkdir -p "$kettle_home/.kettle" "$kettle_home/metastore"
port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(("127.0.0.1", 0))
    print(sock.getsockname()[1])
PY
)"
server_endpoint="opc.tcp://127.0.0.1:$port/gateway/"
runtime_ktr="$test_dir/opcua-gateway-read-to-server.ktr"
log="$test_dir/pan.log"
cp "$fixture" "$runtime_ktr"
python3 - "$runtime_ktr" "$port" "$source_endpoint" "$server_data_type" "$value_field" <<'PY'
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
text = text.replace("<port>${OPCUA_SERVER_TEST_PORT}</port>", f"<port>{sys.argv[2]}</port>")
text = text.replace("<endpoint>${OPCUA_TEST_ENDPOINT}</endpoint>", f"<endpoint>{sys.argv[3]}</endpoint>")
text = text.replace("<dataType>UInt64</dataType>", f"<dataType>{sys.argv[4]}</dataType>")
text = text.replace("<inputField>value_native</inputField>", f"<inputField>{sys.argv[5]}</inputField>")
path.write_text(text, encoding="utf-8")
PY

export OPCUA_TEST_ENDPOINT="$source_endpoint"
export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$kettle_home/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms256m -Xmx1024m -Duser.home=$kettle_home"

pan_pid=""
cleanup() {
  if [[ -n "$pan_pid" ]] && kill -0 "$pan_pid" 2>/dev/null; then
    kill "$pan_pid" 2>/dev/null || true
    wait "$pan_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT

"$pan" -file="$runtime_ktr" -level=Basic >"$log" 2>&1 &
pan_pid=$!
ready=0
for _ in $(seq 1 60); do
  if grep -Fq "OPC UA Server started at opc.tcp://127.0.0.1:$port/gateway/" "$log"; then
    ready=1
    break
  fi
  if ! kill -0 "$pan_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$ready" != 1 ]]; then
  cat "$log" >&2
  echo "PDI Pan did not start the gateway fixture. Test log: $log" >&2
  exit 1
fi

export OPCUA_GATEWAY_SOURCE_ENDPOINT="$source_endpoint"
export OPCUA_SERVER_STEP_TEST_ENDPOINT="$server_endpoint"
if ! JAVA_HOME="$java_home" "$maven" -f "$repo_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" \
  "-Dtest=OpcUaServerRuntimeIntegrationTest#$integration_test" test; then
  cat "$log" >&2
  echo "PDI Read-to-Server gateway regression failed. Test log: $log" >&2
  exit 1
fi
echo "PASS PDI Pan gateway: Read Sequence rows were mapped to a browseable UInt64 server variable and followed the changing source."
