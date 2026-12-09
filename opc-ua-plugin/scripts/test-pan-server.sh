#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/../.." && pwd)"
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
maven="${MAVEN_BIN:-$workspace_dir/work/tools/maven/bin/mvn}"
local_repo="${PDI_MAVEN_REPO:-$workspace_dir/work/m2}"
pan="$pdi_home/pan.sh"
fixture="$repo_dir/src/test/resources/pdi/opcua-server-smoke.ktr"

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
if [[ ! -d "$pdi_home/plugins/pdi-opcua-plugin" ]]; then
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
installed_version="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' \
  "$pdi_home/plugins/pdi-opcua-plugin/version.xml" | head -n 1)"
if [[ "$installed_version" != "$expected_version" ]]; then
  echo "Pan regression needs plugin $expected_version, but PDI has $installed_version. Build and install the ZIP first." >&2
  exit 1
fi

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-server-smoke.XXXXXX")"
kettle_home="$test_dir/kettle-home"
mkdir -p "$kettle_home/.kettle" "$kettle_home/metastore"
properties_file="$kettle_home/.kettle/kettle.properties"
port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(("127.0.0.1", 0))
    print(sock.getsockname()[1])
PY
)"
endpoint="opc.tcp://127.0.0.1:$port/test/"
runtime_ktr="$test_dir/opcua-server-smoke.ktr"
log="$test_dir/pan.log"
cp "$fixture" "$runtime_ktr"
python3 - "$runtime_ktr" "$port" <<'PY'
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
text = text.replace("<port>${OPCUA_SERVER_TEST_PORT}</port>", f"<port>{sys.argv[2]}</port>")
path.write_text(text, encoding="utf-8")
PY

export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$kettle_home/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms256m -Xmx1024m -Duser.home=$kettle_home"

port_is_open() {
  python3 - "$1" <<'PY'
import socket
import sys

with socket.socket() as sock:
    sock.settimeout(0.5)
    sys.exit(0 if sock.connect_ex(("127.0.0.1", int(sys.argv[1]))) == 0 else 1)
PY
}

pan_pid=""
cleanup() {
  if [[ -n "$pan_pid" ]] && kill -0 "$pan_pid" 2>/dev/null; then
    kill "$pan_pid" 2>/dev/null || true
    wait "$pan_pid" 2>/dev/null || true
  fi
  rm -f -- "$properties_file"
}
trap cleanup EXIT

"$pan" -file="$runtime_ktr" -level=Detailed >"$log" 2>&1 &
pan_pid=$!
ready=0
for _ in $(seq 1 60); do
  if grep -Fq "OPC UA Server input ended; server remains available" "$log" || port_is_open "$port"; then
    ready=1
    break
  fi
  if ! kill -0 "$pan_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$ready" != 1 ]]; then
  cat "$log" >&2
  echo "PDI Pan did not start the OPC UA Server step. Test log: $log" >&2
  exit 1
fi

export OPCUA_SERVER_STEP_TEST_ENDPOINT="$endpoint"
if ! JAVA_HOME="$java_home" "$maven" -f "$repo_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" \
  -Dtest=OpcUaServerRuntimeIntegrationTest#pdiStepPublishesConfiguredVariableToAnExternalClient test; then
  cat "$log" >&2
  echo "PDI Pan OPC UA Server regression failed. Test log: $log" >&2
  exit 1
fi
echo "PASS PDI Pan OPC UA Server: multiple source NodeIds updated only their mapped Int32 variables; client Browse/Read passed"

if kill -0 "$pan_pid" 2>/dev/null; then
  kill "$pan_pid" 2>/dev/null || true
  wait "$pan_pid" 2>/dev/null || true
fi
pan_pid=""

auth_port="$(python3 - <<'PY'
import socket
with socket.socket() as sock:
    sock.bind(("127.0.0.1", 0))
    print(sock.getsockname()[1])
PY
)"
auth_endpoint="opc.tcp://127.0.0.1:$auth_port/test/"
auth_runtime_ktr="$test_dir/opcua-server-no-security-auth.ktr"
auth_log="$test_dir/pan-no-security-auth.log"
auth_fixture="$repo_dir/src/test/resources/pdi/opcua-server-no-security-auth.ktr"
cp "$auth_fixture" "$auth_runtime_ktr"
python3 - "$auth_runtime_ktr" "$auth_port" <<'PY'
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
text = text.replace("<port>${OPCUA_SERVER_TEST_PORT}</port>", f"<port>{sys.argv[2]}</port>")
path.write_text(text, encoding="utf-8")
PY
mapfile -t test_credentials < <(python3 - <<'PY'
import secrets
print("pdi-test-" + secrets.token_hex(8))
print(secrets.token_urlsafe(32))
PY
)
export OPCUA_SERVER_TEST_USERNAME="${test_credentials[0]}"
export OPCUA_SERVER_TEST_PASSWORD="${test_credentials[1]}"
unset test_credentials
python3 - "$properties_file" <<'PY'
import os
import sys

with open(sys.argv[1], "w", encoding="utf-8") as properties:
    properties.write("OPCUA_SERVER_TEST_USERNAME=" + os.environ["OPCUA_SERVER_TEST_USERNAME"] + "\n")
    properties.write("OPCUA_SERVER_TEST_PASSWORD=" + os.environ["OPCUA_SERVER_TEST_PASSWORD"] + "\n")
PY
chmod 600 "$properties_file"

"$pan" -file="$auth_runtime_ktr" -level=Detailed >"$auth_log" 2>&1 &
pan_pid=$!
ready=0
for _ in $(seq 1 60); do
  if grep -Fq "OPC UA Server input ended; server remains available" "$auth_log" || port_is_open "$auth_port"; then
    ready=1
    break
  fi
  if ! kill -0 "$pan_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$ready" != 1 ]]; then
  cat "$auth_log" >&2
  echo "PDI Pan did not start the no-security username-auth server. Test log: $auth_log" >&2
  exit 1
fi

export OPCUA_SERVER_USERNAME_TEST_ENDPOINT="$auth_endpoint"
if ! JAVA_HOME="$java_home" "$maven" -f "$repo_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" \
  -Dtest=OpcUaServerRuntimeIntegrationTest#pdiStepPublishesNoSecurityUsernameAuthenticationWithoutCertificates test; then
  cat "$auth_log" >&2
  echo "PDI Pan no-security username-auth regression failed. Test log: $auth_log" >&2
  exit 1
fi
echo "PASS PDI Pan OPC UA Server: SecurityPolicy=None accepted the configured username/password without certificate files and rejected an invalid password"
