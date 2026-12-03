#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/../.." && pwd)"
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/linux/java11}"
endpoint="${OPCUA_TEST_ENDPOINT:-opc.tcp://127.0.0.1:4842/wii/}"
password="${OPCUA_TEST_PASSWORD:-}"
pan="$pdi_home/pan.sh"
ktr="$repo_dir/src/test/resources/pdi/opcua-write-regression.ktr"
static_ktr="$repo_dir/src/test/resources/pdi/opcua-write-static-regression.ktr"
server_certificate="${OPCUA_TEST_SERVER_CERT:-}"

if [[ -z "$password" ]]; then
  echo "Set OPCUA_TEST_PASSWORD for the secure write-test simulator." >&2
  exit 1
fi
if [[ -n "$server_certificate" && ! -r "$server_certificate" ]]; then
  echo "OPCUA_TEST_SERVER_CERT is not readable: $server_certificate" >&2
  exit 1
fi
if [[ ! -x "$pan" || ! -x "$java_home/bin/java" ]]; then
  echo "PDI Pan or JDK 11 not found. Set PDI_HOME and PDI_JAVA_HOME." >&2
  exit 1
fi

test_root="$workspace_dir/work/pdi-transformations"
mkdir -p "$test_root"
test_dir="$(mktemp -d "$test_root/opcua-write-regression.XXXXXX")"
kettle_home="$test_dir/kettle-home"
mkdir -p "$kettle_home/.kettle" "$kettle_home/metastore"
properties_file="$kettle_home/.kettle/kettle.properties"
output_base="$test_dir/write-readback"
write_output_base="$test_dir/write-status"
static_output_base="$test_dir/static-write-readback"
static_status_base="$test_dir/static-write-status"
log="$test_dir/pan.log"
runtime_ktr="$ktr"
cleanup() {
  rm -f -- "$properties_file"
  unset OPCUA_TEST_PASSWORD
}
trap cleanup EXIT

python3 - "$properties_file" <<'PY'
import os
import sys

password = os.environ["OPCUA_TEST_PASSWORD"]
escaped = []
for character in password:
    code = ord(character)
    if character in "\\:=#! " :
        escaped.append("\\" + character)
    elif code < 0x20 or code > 0x7E:
        encoded = character.encode("utf-16-be")
        escaped.extend(
            f"\\u{int.from_bytes(encoded[index:index + 2], 'big'):04X}"
            for index in range(0, len(encoded), 2)
        )
    else:
        escaped.append(character)
with open(sys.argv[1], "w", encoding="ascii", newline="\n") as output:
    output.write("OPCUA_TEST_PASSWORD=" + "".join(escaped) + "\n")
PY
unset OPCUA_TEST_PASSWORD

if [[ -n "$server_certificate" ]]; then
  runtime_ktr="$test_dir/opcua-write-regression-trusted-cert.ktr"
  python3 - "$ktr" "$runtime_ktr" "$server_certificate" <<'PY'
import sys
import xml.etree.ElementTree as ET

source, target, certificate = sys.argv[1:]
tree = ET.parse(source)
for step in tree.getroot().findall("step"):
    if step.findtext("type") not in {"OpcUaWrite", "OpcUaRead"}:
        continue
    step.find("serverCertificate").text = certificate
    step.find("trustAllServerCertificates").text = "N"
tree.write(target, encoding="UTF-8", xml_declaration=True)
PY
fi

runtime_static_ktr="$static_ktr"
if [[ -n "$server_certificate" ]]; then
  runtime_static_ktr="$test_dir/opcua-write-static-regression-trusted-cert.ktr"
  python3 - "$static_ktr" "$runtime_static_ktr" "$server_certificate" <<'PY'
import sys
import xml.etree.ElementTree as ET

source, target, certificate = sys.argv[1:]
tree = ET.parse(source)
for step in tree.getroot().findall("step"):
    if step.findtext("type") not in {"OpcUaWrite", "OpcUaRead"}:
        continue
    step.find("serverCertificate").text = certificate
    step.find("trustAllServerCertificates").text = "N"
tree.write(target, encoding="UTF-8", xml_declaration=True)
PY
fi

export PENTAHO_JAVA_HOME="$java_home"
export KETTLE_HOME="$kettle_home"
export PENTAHO_METASTORE_FOLDER="$kettle_home/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms1024m -Xmx2048m -Duser.home=$kettle_home"

if ! timeout "${PAN_CASE_TIMEOUT:-120s}" "$pan" -file="$runtime_ktr" -level=Basic \
  -param:OPCUA_TEST_ENDPOINT="$endpoint" \
  -param:OPCUA_TEST_OUTPUT="$output_base" \
  -param:OPCUA_WRITE_OUTPUT="$write_output_base" >"$log" 2>&1; then
  cat "$log" >&2
  echo "OPC UA Write Pan regression failed. Log: $log" >&2
  exit 1
fi

python3 - "$output_base.csv" "$write_output_base.csv" <<'PY'
import csv
import sys

expected = {
    "int32": ("123", "Int32"),
    "boolean": ("true", "Boolean"),
    "string": ("writer regression", "String"),
}
def rows(path):
    with open(path, newline="", encoding="utf-8") as source:
        return list(csv.DictReader(source, delimiter=";"))

readback = rows(sys.argv[1])
writes = rows(sys.argv[2])
assert len(readback) == len(writes) == 3, (len(readback), len(writes))
for row in writes:
    requested = row["data_type"].strip().lower()
    assert requested in expected, f"unexpected input data type: {requested}"
    assert row["opcua_write_success"].lower() in {"y", "true", "1"}, row
    assert row["opcua_write_status"].startswith("StatusCode{name=Good"), row
    assert row["opcua_write_data_type"] == expected[requested][1], row
for row in readback:
    requested = row["data_type"].strip().lower()
    assert requested in expected, f"unexpected input data type: {requested}"
    assert row["opcua_status"].startswith("StatusCode{name=Good"), row
    value, value_type = expected[requested]
    assert row["opcua_value_native"] == value, row
    assert row["opcua_value_type"] == value_type, row
print("PASS OPC UA Write: 3 rows with Int32, Boolean and String written and read back")
PY

static_log="$test_dir/pan-static.log"
if ! timeout "${PAN_CASE_TIMEOUT:-120s}" "$pan" -file="$runtime_static_ktr" -level=Basic \
  -param:OPCUA_TEST_ENDPOINT="$endpoint" \
  -param:OPCUA_STATIC_VALUE=456 \
  -param:OPCUA_STATIC_OUTPUT="$static_output_base" \
  -param:OPCUA_STATIC_STATUS_OUTPUT="$static_status_base" >"$static_log" 2>&1; then
  cat "$static_log" >&2
  echo "OPC UA static Write Pan regression failed. Log: $static_log" >&2
  exit 1
fi

python3 - "$static_output_base.csv" "$static_status_base.csv" <<'PY'
import csv
import sys

def rows(path):
    with open(path, newline="", encoding="utf-8") as source:
        return list(csv.DictReader(source, delimiter=";"))

readback = rows(sys.argv[1])
writes = rows(sys.argv[2])
assert len(readback) == len(writes) == 1, (len(readback), len(writes))
write = writes[0]
assert write["opcua_write_data_type"] == "Int32", write
assert write["opcua_write_success"].lower() in {"y", "true", "1"}, write
assert write["opcua_write_status"].startswith("StatusCode{name=Good"), write
result = readback[0]
assert result["value_native"] == "456", result
assert result["value_type"] == "Int32", result
assert result["status"].startswith("StatusCode{name=Good"), result
print("PASS OPC UA Write single-node mode: one manual Int32 value written with Good status and read back")
PY
