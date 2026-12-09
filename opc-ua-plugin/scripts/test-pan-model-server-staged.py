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
HAS_COMPONENT = 47
ORGANIZES = 35
HAS_SUBTYPE = 45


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


async def forward_targets(node, reference_type):
    from asyncua import ua

    references = await node.get_references(
        refs=ua.NodeId(reference_type, 0), direction=ua.BrowseDirection.Forward,
        includesubtypes=False)
    return {reference.NodeId for reference in references}


async def inverse_targets(node, reference_type):
    from asyncua import ua

    references = await node.get_references(
        refs=ua.NodeId(reference_type, 0), direction=ua.BrowseDirection.Inverse,
        includesubtypes=False, nodeclassmask=ua.NodeClass.ObjectType)
    return [reference.NodeId for reference in references]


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
    namespace_uris = await model_client.get_namespace_array()
    machinery_ns = namespace_uris.index(MACHINERY_URI)
    di_uri = "http://opcfoundation.org/UA/DI/"
    di_ns = namespace_uris.index(di_uri)
    assert namespace_uris[machinery_ns] == MACHINERY_URI
    assert namespace_uris[di_ns] == di_uri
    source_nodes = [source_client.get_node(ua.NodeId(tag, source_ns)) for tag in SOURCE_TAGS]
    targets = [model_client.get_node(ua.NodeId(node_id, model_ns)) for node_id in TARGET_IDS]

    objects = await model_client.get_node(ua.NodeId(85, 0)).get_children()
    roots = {item.nodeid for item in objects}
    filling_id = ua.NodeId(1000, model_ns)
    casting_id = ua.NodeId(2000, model_ns)
    assert filling_id in roots, f"1.035 numeric workplace instance missing under Objects: {roots}"
    assert casting_id in roots, f"1.040 numeric workplace instance missing under Objects: {roots}"
    filling = model_client.get_node(filling_id)
    casting = model_client.get_node(casting_id)
    assert (await filling.read_browse_name()).Name == "Workplace", "1.035 BrowseName must be generic Workplace."
    assert (await casting.read_browse_name()).Name == "Workplace", "1.040 BrowseName must be generic Workplace."
    assert (await filling.read_display_name()).Text == "1.035 Filling", "Readable 1.035 DisplayName is missing."
    assert (await casting.read_display_name()).Text == "1.040 Casting", "Readable 1.040 DisplayName is missing."
    assert await model_client.get_node(ua.NodeId(
        "Workplace.1.035/WorkplaceId", model_ns)).read_value() == "1.035", "1.035 WorkplaceId property is incorrect."
    assert await model_client.get_node(ua.NodeId(
        "Workplace.1.040/WorkplaceId", model_ns)).read_value() == "1.040", "1.040 WorkplaceId property is incorrect."
    filling_asset_id = await model_client.get_node(ua.NodeId(
        "Workplace.1.035/Identification/AssetId", model_ns)).read_value()
    casting_asset_id = await model_client.get_node(ua.NodeId(
        "Workplace.1.040/Identification/AssetId", model_ns)).read_value()
    assert filling_asset_id.startswith("EXAMPLE-") and filling_asset_id != "1.035"
    assert casting_asset_id.startswith("EXAMPLE-") and casting_asset_id != "1.040"

    filling_asset_ids = await forward_targets(filling, HAS_COMPONENT)
    casting_asset_ids = await forward_targets(casting, HAS_COMPONENT)
    vessel_id = ua.NodeId("Workplace.1.040/CastingVessel", model_ns)
    nozzle_ids = {ua.NodeId(f"Workplace.1.040/Nozzle{number}", model_ns) for number in range(1, 5)}
    assert vessel_id in casting_asset_ids, f"1.040 vessel component is missing: {casting_asset_ids}"
    assert nozzle_ids <= casting_asset_ids, f"Nozzle component references are missing: {casting_asset_ids}"
    assert ua.NodeId("Workplace.1.035/BucketTransport", model_ns) in filling_asset_ids, "1.035 BucketTransport is missing."
    vessel_components = {node_id for node_id in casting_asset_ids
                         if "CastingVessel" in str(node_id.Identifier)}
    assert vessel_components == {vessel_id}, f"Expected exactly one casting-vessel/tower component, found {vessel_components}."
    vessel = model_client.get_node(vessel_id)
    assert (await vessel.read_display_name()).Text == "Gießbehälter (Gießturm)"
    stirrer_ids = await forward_targets(vessel, HAS_COMPONENT)
    expected_stirrers = {ua.NodeId(f"Workplace.1.040/CastingVessel/Stirrer{number}", model_ns)
                         for number in (1, 2)}
    assert stirrer_ids == expected_stirrers | {
        ua.NodeId("Workplace.1.040/CastingVessel/Identification", model_ns),
        ua.NodeId("Workplace.1.040/CastingVessel/process_snapshot", model_ns),
        ua.NodeId("Workplace.1.040/CastingVessel/CurrentShot", model_ns)}, f"Vessel component tree differs: {stirrer_ids}"
    assert not (stirrer_ids & nozzle_ids), "Nozzles must not be mechanically attached to the vessel."
    nozzle_components = set()
    for node_id in casting_asset_ids:
        browse_name = await model_client.get_node(node_id).read_browse_name()
        if browse_name.Name.startswith("Nozzle"):
            nozzle_components.add(node_id)
    assert nozzle_components == nozzle_ids, "1.040 must expose exactly four distinguishable nozzle components."
    nozzle_folder = model_client.get_node(ua.NodeId("Workplace.1.040/Nozzles", model_ns))
    assert await forward_targets(nozzle_folder, ORGANIZES) == nozzle_ids
    shared_actuation = await model_client.get_node(ua.NodeId(
        "Workplace.1.040/Nozzles/SharedActuation", model_ns)).read_value()
    assert "all four nozzles actuate together during one shot" in shared_actuation.lower()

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
    machinery_item = model_client.get_node(ua.NodeId(1004, machinery_ns))
    machine = model_client.get_node(ua.NodeId(1012, machinery_ns))
    machinery_component = model_client.get_node(ua.NodeId(1005, machinery_ns))
    functional_group = model_client.get_node(ua.NodeId(1005, di_ns))
    machinery_item_parents = await inverse_targets(machinery_item, HAS_SUBTYPE)
    machine_parents = await inverse_targets(machine, HAS_SUBTYPE)
    component_parents = await inverse_targets(machinery_component, HAS_SUBTYPE)
    print("HAS-SUBTYPE TARGETS:", {
        "MachineryItemIdentificationType": machinery_item_parents,
        "MachineIdentificationType": machine_parents,
        "MachineryComponentIdentificationType": component_parents,
        "expected FunctionalGroupType": functional_group.nodeid,
        "expected MachineryItemIdentificationType": machinery_item.nodeid,
    })
    assert machinery_item_parents == [functional_group.nodeid], "MachineryItemIdentificationType must derive directly from DI FunctionalGroupType exactly once."
    assert machine_parents == [machinery_item.nodeid], "MachineIdentificationType must remain a direct subtype of MachineryItemIdentificationType exactly once."
    assert component_parents == [machinery_item.nodeid], "MachineryComponentIdentificationType must remain a direct subtype of MachineryItemIdentificationType exactly once."

    snapshots = [await read_data(node) for node in targets]
    assert all(value.StatusCode.name == WAIT_STATUS for value in snapshots), snapshots
    assert all(value.Value.Value is None for value in snapshots), snapshots
    print("BEFORE INPUT:", [(value.StatusCode.name, value.Value.Value) for value in snapshots])
    print("MODEL CHECKS: numeric workplace IDs, WorkplaceId, one casting vessel, 2 stirrers, 4 nozzles, shared actuation, actual DI→Machinery HasSubtype refs, live targets waiting, LocalizedText, Double, kg/mm")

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
        import traceback
        print(f"FAIL: {error!r}", file=sys.stderr)
        traceback.print_exc()
        sys.exit(1)
