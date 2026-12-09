#!/usr/bin/env python3
"""Verify row-by-row OPC UA Read → Model Server updates against the test source."""

import asyncio
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET


REPO = Path(__file__).resolve().parents[1]
WORKSPACE = REPO.parent.parent
FIXTURE = REPO / "src/test/resources/pdi/opcua-model-server-v1-read-gated.ktr"
SOURCE_ENDPOINT = "opc.tcp://127.0.0.1:4846/model-source/"
SOURCE_URI = "urn:kubischraumzentriert:pdi:model-server:test-source:v1"
MODEL_URI = "urn:kubischraumzentriert:pdi:model-server:synthetic-v1"
MACHINERY_URI = "http://opcfoundation.org/UA/Machinery/"
EXPECTED = ["SYNTH-BUCKET-0008", 43.5, 9.25]
SOURCE_INITIAL = ["SYNTH-BUCKET-0007", 42.5, 8.25]
SOURCE_TAGS = ["F1035_BKT_TRSP_NR", "C1040_K01_MAT_KG", "C1040_SHOT_P1_FILL_MM"]
TARGET_IDS = [
    "Workplace.1.035/BucketTransport/bucket_transport_id",
    "Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value",
    "Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level",
]
WAIT_STATUS = "BadWaitingForInitialData"


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def wait_for_source(python, timeout=15):
    probe = """import asyncio
from asyncua import Client
async def main():
    async with Client('""" + SOURCE_ENDPOINT + """'):
        pass
asyncio.run(main())"""
    command = [python, "-c", probe]
    # Use an OPC-UA client probe rather than relying on a fixed startup delay.
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = subprocess.run(command, capture_output=True, text=True, timeout=4)
        if result.returncode == 0:
            return
        time.sleep(0.2)
    raise TimeoutError("Test source is not reachable at " + SOURCE_ENDPOINT)


def pan_tail(path):
    if not path.exists():
        return ""
    return "\n".join(path.read_text(encoding="utf-8", errors="replace").splitlines()[-80:])


async def connect_until_ready(endpoint, process, timeout=90):
    from asyncua import Client

    deadline = time.monotonic() + timeout
    last_error = None
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Pan exited before {endpoint} became available (exit={process.returncode}).")
        try:
            client = Client(endpoint)
            await client.connect()
            return client
        except Exception as error:
            last_error = error
            await asyncio.sleep(0.2)
    raise TimeoutError(f"OPC UA endpoint did not become available: {endpoint}: {last_error}")


async def read_data(node):
    return await node.read_data_value(raise_on_bad_status=False)


async def reset_source_values():
    from asyncua import Client, ua

    async with Client(SOURCE_ENDPOINT) as client:
        source_ns = (await client.get_namespace_array()).index(SOURCE_URI)
        for tag, value in zip(SOURCE_TAGS, SOURCE_INITIAL):
            node = client.get_node(ua.NodeId(tag, source_ns))
            if isinstance(value, str):
                await node.write_value(value)
            else:
                await node.write_value(ua.Variant(value, ua.VariantType.Double))


async def check_and_stage(model_endpoint, source_client, model_client):
    from asyncua import ua

    source_ns = (await source_client.get_namespace_array()).index(SOURCE_URI)
    model_ns = (await model_client.get_namespace_array()).index(MODEL_URI)
    machinery_ns = (await model_client.get_namespace_array()).index(MACHINERY_URI)
    source_nodes = [source_client.get_node(ua.NodeId(tag, source_ns)) for tag in SOURCE_TAGS]
    targets = [model_client.get_node(ua.NodeId(node_id, model_ns)) for node_id in TARGET_IDS]

    objects = await model_client.get_node(ua.NodeId(85, 0)).get_children()
    roots = {item.nodeid for item in objects}
    assert ua.NodeId("Workplace.1.035", model_ns) in roots
    assert ua.NodeId("Workplace.1.040", model_ns) in roots

    manufacturer = model_client.get_node(ua.NodeId("Workplace.1.035/Identification/Manufacturer", model_ns))
    manufacturer_value = await manufacturer.read_value()
    assert manufacturer_value.Text == "Synthetic Example"
    assert (await manufacturer.read_data_type()).Identifier == ua.ObjectIds.LocalizedText

    amount_type = await targets[1].read_data_type()
    height_type = await targets[2].read_data_type()
    assert amount_type.Identifier == ua.ObjectIds.Double
    assert height_type.Identifier == ua.ObjectIds.Double
    amount_unit = await model_client.get_node(ua.NodeId(
        "Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/unit", model_ns)).read_value()
    height_unit = await model_client.get_node(ua.NodeId(
        "Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/unit", model_ns)).read_value()
    assert (amount_unit, height_unit) == ("kg", "mm")
    machinery_types = model_client.get_node(ua.NodeId(1004, machinery_ns))
    subtype_ids = {node.nodeid for node in await machinery_types.get_children()}
    assert ua.NodeId(1012, machinery_ns) in subtype_ids

    snapshots = [await read_data(node) for node in targets]
    assert all(value.StatusCode.name == WAIT_STATUS for value in snapshots), snapshots
    assert all(value.Value.Value is None for value in snapshots), snapshots
    print("BEFORE INPUT:", [(value.StatusCode.name, value.Value.Value) for value in snapshots])
    print("MODEL CHECKS: hierarchy, Machinery type relation, LocalizedText manufacturer, Double types, kg/mm units")

    for changed_index, (source_node, expected) in enumerate(zip(source_nodes, EXPECTED)):
        if isinstance(expected, str):
            await source_node.write_value(expected)
        else:
            await source_node.write_value(ua.Variant(expected, ua.VariantType.Double))

        deadline = time.monotonic() + 15
        current = None
        while time.monotonic() < deadline:
            current = [await read_data(node) for node in targets]
            if (current[changed_index].StatusCode.is_good()
                    and current[changed_index].Value.Value == expected):
                break
            await asyncio.sleep(0.1)
        assert current is not None and current[changed_index].StatusCode.is_good() \
            and current[changed_index].Value.Value == expected, (
                f"Timed out waiting for {SOURCE_TAGS[changed_index]}: {current}")
        for index, value in enumerate(current):
            if index == changed_index:
                continue
            assert value.StatusCode.value == snapshots[index].StatusCode.value, (
                SOURCE_TAGS[changed_index], TARGET_IDS[index], value, snapshots[index])
            assert value.Value.Value == snapshots[index].Value.Value, (
                SOURCE_TAGS[changed_index], TARGET_IDS[index], value, snapshots[index])
        snapshots = current
        print("STAGE:", SOURCE_TAGS[changed_index], "→", TARGET_IDS[changed_index],
              "=", expected, "; all targets:",
              [(value.StatusCode.name, value.Value.Value) for value in snapshots])



async def run_staged_pan_test(endpoint, process):
    from asyncua import Client

    source_client = Client(SOURCE_ENDPOINT)
    model_client = None
    await source_client.connect()
    try:
        model_client = await connect_until_ready(endpoint, process)
        await check_and_stage(endpoint, source_client, model_client)
    finally:
        if model_client is not None:
            await model_client.disconnect()
        await source_client.disconnect()


def main():
    pdi_home = Path(os.environ.get("PDI_HOME", WORKSPACE / "work/pdi-model-runtime/data-integration"))
    java_home = Path(os.environ.get("PDI_JAVA_HOME", WORKSPACE / "work/tools/java11"))
    python = os.environ.get("OPCUA_TEST_PYTHON",
        str(WORKSPACE / "opc-ua-server/.venv/bin/python"))
    if Path(python).resolve() != Path(sys.executable).resolve():
        os.execv(python, [python, str(Path(__file__).resolve())])
    pan = pdi_home / "pan.sh"
    installed = pdi_home / "plugins/pdi-opcua-plugin/version.xml"
    version = ET.parse(REPO / "pom.xml").getroot().findtext("{http://maven.apache.org/POM/4.0.0}version")
    if not pan.is_file() or not (java_home / "bin/java").is_file():
        raise RuntimeError("Set PDI_HOME to an isolated PDI data-integration folder and PDI_JAVA_HOME to JDK 11.")
    if not installed.is_file():
        raise RuntimeError("Install the candidate plugin ZIP in the isolated PDI_HOME before running Pan.")
    version_root = ET.parse(installed).getroot()
    installed_version = version_root.text if version_root.tag == "version" else version_root.findtext("version")
    if installed_version != version:
        raise RuntimeError(f"Expected plugin {version} in isolated PDI_HOME, found {installed_version}.")
    wait_for_source(python)
    asyncio.run(reset_source_values())

    port = free_port()
    endpoint = f"opc.tcp://127.0.0.1:{port}/model/"
    with tempfile.TemporaryDirectory(prefix="pdi-model-server-staged-pan-") as temporary:
        root = Path(temporary)
        home = root / "home"
        (home / ".kettle").mkdir(parents=True)
        (home / "metastore").mkdir()
        ktr_text = FIXTURE.read_text(encoding="utf-8")
        ktr_text = ktr_text.replace("<port>${OPCUA_MODEL_SERVER_TEST_PORT}</port>", f"<port>{port}</port>")
        if "${OPCUA_MODEL_SERVER_TEST_PORT}" in ktr_text:
            raise RuntimeError("Could not assign a temporary model-server endpoint to the KTR fixture.")
        ktr = root / "model-server-read-gated.ktr"
        ktr.write_text(ktr_text, encoding="utf-8")
        log_path = root / "pan.log"
        env = os.environ.copy()
        env.update({
            "PENTAHO_JAVA_HOME": str(java_home),
            "KETTLE_HOME": str(home),
            "PENTAHO_METASTORE_FOLDER": str(home / "metastore"),
            "PENTAHO_DI_JAVA_OPTIONS": f"-Xms256m -Xmx1024m -Duser.home={home}",
        })
        with log_path.open("w", encoding="utf-8") as log:
            process = subprocess.Popen([str(pan), f"-file={ktr}", "-level=Detailed"],
                cwd=REPO, env=env, stdout=log, stderr=subprocess.STDOUT)
            try:
                asyncio.run(run_staged_pan_test(endpoint, process))
                print("PASS: all three source tags updated only their mapped targets, one at a time.")
            except Exception:
                print(pan_tail(log_path), file=sys.stderr)
                raise
            finally:
                if process.poll() is None:
                    process.terminate()
                    try:
                        process.wait(timeout=10)
                    except subprocess.TimeoutExpired:
                        process.kill()
                        process.wait(timeout=5)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"FAIL: {error}", file=sys.stderr)
        sys.exit(1)
