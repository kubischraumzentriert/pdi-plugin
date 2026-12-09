#!/usr/bin/env python3
"""Run the model-server CSV fixture in isolated Pan and verify final reads via asyncua."""

import asyncio
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET


REPO = Path(__file__).resolve().parents[1]
WORKSPACE = REPO.parent.parent
FIXTURE = REPO / "src/test/resources/pdi/opcua-model-server-v1.ktr"


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def wait_for_port(port, process, timeout=90):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Pan exited before the endpoint opened (exit={process.returncode}).")
        with socket.socket() as sock:
            sock.settimeout(0.25)
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                return
        time.sleep(0.2)
    raise TimeoutError("Pan did not open the model endpoint in time.")


def read_pan_tail(log_path):
    if not log_path.exists():
        return ""
    return "\n".join(log_path.read_text(encoding="utf-8", errors="replace").splitlines()[-60:])


async def check_endpoint(endpoint):
    from asyncua import Client, ua

    async with Client(endpoint) as client:
        namespace_uris = await client.get_namespace_array()
        model_ns = namespace_uris.index("urn:kubischraumzentriert:pdi:model-server:synthetic-v1")
        machinery_ns = namespace_uris.index("http://opcfoundation.org/UA/Machinery/")
        bucket_id = ua.NodeId("Workplace.1.035/BucketTransport/bucket_transport_id", model_ns)
        amount_id = ua.NodeId("Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value", model_ns)
        height_id = ua.NodeId("Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level", model_ns)
        bucket, amount, height = (client.get_node(node_id) for node_id in (bucket_id, amount_id, height_id))

        object_children = await client.get_node(ua.NodeId(85, 0)).get_children()
        root_ids = {child.nodeid for child in object_children}
        assert ua.NodeId("Workplace.1.035", model_ns) in root_ids, "1.035 tree was not available before input."
        assert ua.NodeId("Workplace.1.040", model_ns) in root_ids, "1.040 tree was not available before input."
        manufacturer = client.get_node(ua.NodeId("Workplace.1.035/Identification/Manufacturer", model_ns))
        manufacturer_value = await manufacturer.read_value()
        assert manufacturer_value.Text == "Synthetic Example"
        assert (await manufacturer.read_data_type()).Identifier == ua.ObjectIds.LocalizedText

        targets = [bucket, amount, height]
        expected = ["SYNTH-BUCKET-0007", 42.5, 8.25]
        values = [await node.read_data_value() for node in targets]
        assert [value.StatusCode.is_good() for value in values] == [True, True, True], values
        assert [value.Value.Value for value in values] == expected, values
        print("READ BACK:", [(value.StatusCode.name, value.Value.Value) for value in values])
        print("MODEL INDEX:", model_ns, "MACHINERY INDEX:", machinery_ns)

        amount_unit = await client.get_node(ua.NodeId(
            "Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/unit", model_ns)).read_value()
        height_unit = await client.get_node(ua.NodeId(
            "Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/unit", model_ns)).read_value()
        assert amount_unit == "kg" and height_unit == "mm", (amount_unit, height_unit)
        print("STATIC UNITS:", amount_unit, height_unit)


def main():
    pdi_home = Path(os.environ.get("PDI_HOME", WORKSPACE / "work/pdi-model-runtime/data-integration"))
    java_home = Path(os.environ.get("PDI_JAVA_HOME", WORKSPACE / "work/tools/java11"))
    python = os.environ.get("OPCUA_TEST_PYTHON",
        str(WORKSPACE / "work/opc_codesys_wiiremote/wii-remote-adapter/.venv/bin/python"))
    pan = pdi_home / "pan.sh"
    version = ET.parse(REPO / "pom.xml").getroot().findtext("{http://maven.apache.org/POM/4.0.0}version")
    installed = pdi_home / "plugins/pdi-opcua-plugin/version.xml"
    if not pan.is_file() or not (java_home / "bin/java").is_file():
        raise RuntimeError("Set PDI_HOME to an isolated PDI data-integration folder and PDI_JAVA_HOME to JDK 11.")
    installed_version = None
    if installed.is_file():
        version_root = ET.parse(installed).getroot()
        installed_version = version_root.text if version_root.tag == "version" else version_root.findtext("version")
    if installed_version != version:
        raise RuntimeError(f"Install plugin {version} in the isolated PDI_HOME before running this Pan test.")
    if Path(python).resolve() != Path(sys.executable).resolve():
        os.execv(python, [python, str(Path(__file__).resolve())])
    probe = subprocess.run([sys.executable, "-c", "import asyncua"], capture_output=True, text=True)
    if probe.returncode:
        raise RuntimeError("asyncua is required for the independent OPC UA client. Set OPCUA_TEST_PYTHON.\n" + probe.stderr)

    port = free_port()
    endpoint = f"opc.tcp://127.0.0.1:{port}/model/"
    with tempfile.TemporaryDirectory(prefix="pdi-model-server-pan-") as temporary:
        root = Path(temporary)
        home = root / "home"
        (home / ".kettle").mkdir(parents=True)
        (home / "metastore").mkdir()
        shutil.copyfile(REPO / "src/test/resources/pdi/opcua-model-server-v1.csv",
            root / "opcua-model-server-v1.csv")
        ktr_text = FIXTURE.read_text(encoding="utf-8")
        ktr_text = ktr_text.replace("<port>${OPCUA_MODEL_SERVER_TEST_PORT}</port>", f"<port>{port}</port>")
        ktr_text = ktr_text.replace("<filename>${OPCUA_MODEL_INPUT_FILE}</filename>",
            f"<filename>{root / 'opcua-model-server-v1.csv'}</filename>")
        if "${OPCUA_MODEL_SERVER_TEST_PORT}" in ktr_text or "${OPCUA_MODEL_INPUT_FILE}" in ktr_text:
            raise RuntimeError("Could not parameterize the Pan fixture for its temporary endpoint and input file.")
        ktr = root / "model-server-controlled.ktr"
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
                wait_for_port(port, process)
                print("ENDPOINT:", endpoint)
                asyncio.run(check_endpoint(endpoint))
                deadline = time.monotonic() + 10
                while time.monotonic() < deadline:
                    if "OPC UA Model Server input ended; server remains available" in log_path.read_text(encoding="utf-8", errors="replace"):
                        break
                    if process.poll() is not None:
                        raise RuntimeError("Pan exited after input ended instead of holding the server open.")
                    time.sleep(0.2)
                else:
                    raise TimeoutError("Pan did not report end-of-input while keeping its endpoint active.")
                print("PASS: Pan input updated all three mapped model variables; an independent asyncua client read the expected values and units.")
            except Exception:
                print(read_pan_tail(log_path), file=sys.stderr)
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
