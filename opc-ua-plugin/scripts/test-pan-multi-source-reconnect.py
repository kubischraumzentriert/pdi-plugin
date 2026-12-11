#!/usr/bin/env python3
"""Exercise a real source-process outage through the multi-source Pan gateway."""

from __future__ import annotations

import asyncio
import csv
import os
import signal
import socket
import subprocess
import sys
import time
from urllib.parse import urlparse
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path
from typing import Any

from asyncua import Client


PLUGIN_DIR = Path(__file__).resolve().parents[1]
REPO_DIR = PLUGIN_DIR.parent
SERVER_DIR = REPO_DIR / "opc-ua-server"
NAMESPACE_URI = "urn:pentaho:pdi:opcua:multi-source"
AGE_MS = 2500
POLL_INTERVAL_MS = 250
LAST_RUN_DIR: Path | None = None


def required_path(variable: str, default: str) -> Path:
    value = os.environ.get(variable, default)
    # Keep venv Python symlinks intact: resolving to the global interpreter
    # loses the virtual environment's site-packages.
    path = Path(value).expanduser().absolute()
    if not path.exists():
        raise RuntimeError(f"{variable} path does not exist: {path}")
    return path


def free_port(excluded: set[int]) -> int:
    for _ in range(20):
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = int(sock.getsockname()[1])
        if port not in excluded:
            excluded.add(port)
            return port
    raise RuntimeError("Could not allocate distinct free loopback ports")


def write_source_config(base: Path, destination: Path, port: int, offset_x: float = 0.0) -> None:
    text = base.read_text(encoding="utf-8")
    old_endpoint = "opc.tcp://127.0.0.1:4841/wii/"
    new_endpoint = f"opc.tcp://127.0.0.1:{port}/wii/"
    if text.count(old_endpoint) != 1:
        raise RuntimeError(f"Expected exactly one simulator endpoint in {base}")
    text = text.replace(old_endpoint, new_endpoint)
    if offset_x != 0.0:
        text = text.replace("offset_x = 0.0", f"offset_x = {offset_x}")
    destination.write_text(text, encoding="utf-8")


def configure_runtime_ktr(
    destination: Path,
    gateway_port: int,
    endpoint_a: str,
    endpoint_b: str,
    event_output_a: Path,
    event_output_b: Path,
) -> None:
    fixture = PLUGIN_DIR / "src/test/resources/pdi/opcua-multi-source-diagnostics.ktr"
    gap_fixture = PLUGIN_DIR / "src/test/resources/pdi/opcua-read-reconnect-gap-regression.ktr"
    tree = ET.parse(fixture)
    root = tree.getroot()
    steps = {step.findtext("name"): step for step in root.findall("step")}
    root.find("info/description").text = (
        "Reconnect test: SourceA Sequence and SourceB AccelX feed independent targets."
    )

    # Give A a restart-detectable counter and B a changing Double. A synthetic
    # calibration offset makes the two values visibly distinct during the test.
    reader_a = steps["Read SourceA AccelX"]
    reader_a.find("name").text = "Read SourceA Sequence"
    # Kettle variables are not expanded from the Pan process environment by
    # default, so inject the ephemeral local endpoints into this temporary KTR.
    reader_a.find("endpoint").text = endpoint_a
    reader_a.find("nodeIds").text = "Sequence"
    reader_b = steps["Read SourceB Sequence"]
    reader_b.find("name").text = "Read SourceB AccelX"
    reader_b.find("endpoint").text = endpoint_b
    reader_b.find("nodeIds").text = "AccelX"
    for reader in (reader_a, reader_b):
        reader.find("pollingIntervalMs").text = str(POLL_INTERVAL_MS)
        # A finite read lets Pan shut down its error-row outputs naturally so
        # the capture-gap CSV is flushed before the runner inspects it.
        reader.find("pollCount").text = "300"
        reader.find("reportCaptureGaps").text = "Y"

    server = steps["Publish Multi Source"]
    variables = server.find("variables")
    for variable in variables.findall("variable"):
        if variable.findtext("sourceId") == "SourceA":
            variable.find("nodeId").text = "SequenceA"
            variable.find("sourceNodeId").text = "Sequence"
            variable.find("browseName").text = "SequenceA"
            variable.find("dataType").text = "UInt64"
        elif variable.findtext("sourceId") == "SourceB":
            variable.find("nodeId").text = "AccelXB"
            variable.find("sourceNodeId").text = "AccelX"
            variable.find("browseName").text = "AccelXB"
            variable.find("dataType").text = "Double"
    for source in server.find("sourceDiagnostics").findall("source"):
        source.find("maxAgeMs").text = str(AGE_MS)
    server.find("port").text = str(gateway_port)
    for hop in root.find("order").findall("hop"):
        if hop.findtext("from") == "Read SourceA AccelX":
            hop.find("from").text = "Read SourceA Sequence"
        elif hop.findtext("from") == "Read SourceB Sequence":
            hop.find("from").text = "Read SourceB AccelX"

    gap_root = ET.parse(gap_fixture).getroot()
    error_step_template = next(
        step for step in gap_root.findall("step") if step.findtext("name") == "Error CSV"
    )
    error_template = gap_root.find("step_error_handling").find("error")
    order = root.find("order")
    error_handling = root.find("step_error_handling")
    if error_handling is None:
        error_handling = ET.SubElement(root, "step_error_handling")
    error_outputs = {"A": event_output_a, "B": event_output_b}
    for suffix, reader_name, y in (("A", "Read SourceA Sequence", 90), ("B", "Read SourceB AccelX", 440)):
        error_name = f"Reconnect Events {suffix}"
        error_step = ET.fromstring(ET.tostring(error_step_template, encoding="unicode"))
        error_step.find("name").text = error_name
        error_step.find("file/name").text = str(error_outputs[suffix].with_suffix(""))
        gui = error_step.find("GUI")
        gui.find("xloc").text = "900"
        gui.find("yloc").text = str(y)
        root.insert(list(root).index(order), error_step)

        hop = ET.SubElement(order, "hop")
        ET.SubElement(hop, "from").text = reader_name
        ET.SubElement(hop, "to").text = error_name
        ET.SubElement(hop, "enabled").text = "Y"

        error = ET.fromstring(ET.tostring(error_template, encoding="unicode"))
        error.find("source_step").text = reader_name
        error.find("target_step").text = error_name
        error_handling.append(error)
    ET.indent(tree, space="  ")
    tree.write(destination, encoding="UTF-8", xml_declaration=True)


def status_name(data_value: Any) -> str:
    status = data_value.StatusCode
    return getattr(status, "name", str(status))


def date_key(value: Any) -> str | None:
    if value is None:
        return None
    if isinstance(value, datetime):
        return value.isoformat()
    return str(value)


async def read_gateway(client: Client, index: int) -> dict[str, Any]:
    async def read(node_id: str) -> tuple[Any, str]:
        data_value = await client.get_node(f"ns={index};s={node_id}").read_data_value()
        if not data_value.StatusCode.is_good():
            raise RuntimeError(f"Bad gateway status at {node_id}: {data_value.StatusCode}")
        return data_value.Value.Value, status_name(data_value)

    values: dict[str, Any] = {}
    for name in ("SequenceA", "AccelXB"):
        values[name], values[f"{name}.Status"] = await read(name)
    for source_id in ("SourceA", "SourceB"):
        for field in ("LastInputAt", "Freshness", "SourceState"):
            values[f"{source_id}.{field}"], _ = await read(f"Diagnose/{source_id}/{field}")
    return values


async def wait_for_confirmed_stale_a(
    client: Client, index: int, b_last_input: str, timeout: float
) -> dict[str, Any]:
    """Bracket A's value read with two stable STALE diagnostic reads."""
    deadline = time.monotonic() + timeout
    last: dict[str, Any] | None = None
    while time.monotonic() < deadline:
        candidate = await read_gateway(client, index)
        if candidate["SourceA.Freshness"] == "STALE":
            confirmation = await read_gateway(client, index)
            last = confirmation
            same_input_time = date_key(candidate["SourceA.LastInputAt"]) == date_key(
                confirmation["SourceA.LastInputAt"]
            )
            if (confirmation["SourceA.Freshness"] == "STALE" and same_input_time
                    and date_key(confirmation["SourceB.LastInputAt"]) != b_last_input
                    and confirmation["SourceB.Freshness"] == "FRESH"):
                return confirmation
        await asyncio.sleep(0.1)
    raise TimeoutError(f"A did not reach a confirmed stable STALE state; last read: {last}")


async def verify_stale_a_stable_while_b_moves(
    client: Client, index: int, baseline: dict[str, Any], progress_count: int, timeout: float
) -> dict[str, Any]:
    deadline = time.monotonic() + timeout
    b_input_times = {date_key(baseline["SourceB.LastInputAt"])}
    b_values = {baseline["AccelXB"]}
    latest = baseline
    while time.monotonic() < deadline and len(b_input_times) < progress_count + 1:
        latest = await read_gateway(client, index)
        if latest["SourceA.Freshness"] != "STALE":
            raise AssertionError(f"A stopped being STALE before restart: {latest}")
        if (latest["SequenceA"] != baseline["SequenceA"]
                or date_key(latest["SourceA.LastInputAt"]) != date_key(baseline["SourceA.LastInputAt"])):
            raise AssertionError(
                "A changed after the confirmed STALE baseline: "
                f"baseline={baseline}; later={latest}"
            )
        if latest["SourceB.Freshness"] != "FRESH":
            raise AssertionError(f"B stopped being FRESH during A's outage: {latest}")
        b_input_times.add(date_key(latest["SourceB.LastInputAt"]))
        b_values.add(latest["AccelXB"])
        await asyncio.sleep(0.1)
    if len(b_input_times) < progress_count + 1 or len(b_values) < 2:
        raise TimeoutError(f"B did not advance while A remained STALE: {latest}")
    return latest


async def wait_for_snapshot(
    client: Client,
    index: int,
    predicate,
    timeout: float,
    description: str,
) -> dict[str, Any]:
    deadline = time.monotonic() + timeout
    last: dict[str, Any] | None = None
    while time.monotonic() < deadline:
        last = await read_gateway(client, index)
        if predicate(last):
            return last
        await asyncio.sleep(0.1)
    raise TimeoutError(f"Timed out waiting for {description}; last read: {last}")


def source_reachable(endpoint: str) -> bool:
    parsed = urlparse(endpoint)
    try:
        with socket.create_connection((parsed.hostname, parsed.port), timeout=0.5):
            pass
        return True
    except OSError:
        return False


async def wait_source(endpoint: str, process: subprocess.Popen, timeout: float) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Simulator exited early with code {process.returncode}")
        if source_reachable(endpoint):
            return
        await asyncio.sleep(0.1)
    raise TimeoutError(f"Simulator did not become reachable: {endpoint}")


async def wait_source_stopped(endpoint: str, timeout: float) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if not source_reachable(endpoint):
            return
        await asyncio.sleep(0.1)
    raise TimeoutError(f"Stopped simulator still answers: {endpoint}")


def start_simulator(python: Path, config: Path, server_dir: Path, log_path: Path) -> subprocess.Popen:
    env = os.environ.copy()
    env["PYTHONPATH"] = str(server_dir / "src")
    env.pop("WII_POSTGRES_DSN", None)
    log = log_path.open("w", encoding="utf-8")
    process = subprocess.Popen(
        [str(python), "-c", "from wii_adapter.app import main; main()", "--config", str(config)],
        cwd=server_dir,
        env=env,
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    process._test_log = log  # type: ignore[attr-defined]
    return process


def stop_owned_process(
    process: subprocess.Popen | None,
    graceful_timeout: int = 5,
    graceful_signal: int = signal.SIGTERM,
) -> None:
    if process is None:
        return
    if process.poll() is None:
        try:
            os.killpg(process.pid, graceful_signal)
            process.wait(timeout=graceful_timeout)
        except ProcessLookupError:
            process.wait(timeout=graceful_timeout)
        except subprocess.TimeoutExpired:
            try:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
            process.wait(timeout=graceful_timeout)
    log = getattr(process, "_test_log", None)
    if log is not None:
        log.close()


def read_events(path: Path) -> list[dict[str, str]]:
    if not path.exists():
        return []
    with path.open(newline="", encoding="utf-8") as stream:
        return list(csv.DictReader(stream, delimiter=";"))


async def wait_for_pan_log_marker(
    process: subprocess.Popen,
    log_path: Path,
    marker: str,
    timeout: float,
) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Pan exited before '{marker}'; log: {log_path}")
        if log_path.is_file() and marker in log_path.read_text(encoding="utf-8", errors="replace"):
            return
        await asyncio.sleep(0.1)
    raise TimeoutError(f"Timed out waiting for Pan log marker '{marker}'; log: {log_path}")


async def run() -> None:
    global LAST_RUN_DIR
    pdi_home = required_path("PDI_HOME", "/invalid/PDI_HOME")
    java_home = required_path("PDI_JAVA_HOME", "/invalid/PDI_JAVA_HOME")
    pan = pdi_home / "pan.sh"
    java = java_home / "bin/java"
    if not pan.is_file() or not java.is_file():
        raise RuntimeError("PDI_HOME must contain pan.sh and PDI_JAVA_HOME must contain bin/java")
    if "11." not in subprocess.check_output([str(java), "-version"], stderr=subprocess.STDOUT, text=True):
        raise RuntimeError("PDI_JAVA_HOME must point to Java 11")
    expected_version = ET.parse(PLUGIN_DIR / "pom.xml").getroot().findtext(
        "{http://maven.apache.org/POM/4.0.0}version"
    )
    installed_root = ET.parse(pdi_home / "plugins/pdi-opcua-plugin/version.xml").getroot()
    installed_version = (installed_root.findtext("version") or installed_root.text or "").strip()
    if installed_version != expected_version:
        raise RuntimeError(f"Installed plugin {installed_version} does not match source {expected_version}")

    default_python = SERVER_DIR / ".venv/bin/python"
    server_python = required_path("OPCUA_TEST_SERVER_PYTHON", str(default_python))
    test_root = Path(os.environ.get("OPCUA_TEST_OUTPUT_DIR", str(REPO_DIR.parent / "pdi-transformations")))
    test_root.mkdir(parents=True, exist_ok=True)
    run_dir = Path(__import__("tempfile").mkdtemp(prefix="opcua-multisource-reconnect-", dir=test_root))
    LAST_RUN_DIR = run_dir
    print(f"RUN_DIR {run_dir}", flush=True)
    (run_dir / "kettle-home/.kettle").mkdir(parents=True)
    (run_dir / "kettle-home/metastore").mkdir(parents=True)

    used_ports: set[int] = set()
    port_a, port_b, gateway_port = (free_port(used_ports) for _ in range(3))
    endpoint_a = f"opc.tcp://127.0.0.1:{port_a}/wii/"
    endpoint_b = f"opc.tcp://127.0.0.1:{port_b}/wii/"
    gateway = f"opc.tcp://127.0.0.1:{gateway_port}/multi-source/"
    config_a = run_dir / "source-a.toml"
    config_b = run_dir / "source-b.toml"
    write_source_config(SERVER_DIR / "config.pdi-test.toml", config_a, port_a)
    write_source_config(SERVER_DIR / "config.pdi-test.toml", config_b, port_b, offset_x=1000.0)
    runtime_ktr = run_dir / "opcua-multi-source-reconnect.ktr"
    event_a = run_dir / "source-a-gap-events.csv"
    event_b = run_dir / "source-b-gap-events.csv"
    configure_runtime_ktr(runtime_ktr, gateway_port, endpoint_a, endpoint_b, event_a, event_b)
    pan_log_path = run_dir / "pan.log"

    env = os.environ.copy()
    env.update({
        "PENTAHO_JAVA_HOME": str(java_home),
        "KETTLE_HOME": str(run_dir / "kettle-home"),
        "PENTAHO_METASTORE_FOLDER": str(run_dir / "kettle-home/metastore"),
        "PENTAHO_DI_JAVA_OPTIONS": f"-Xms256m -Xmx1024m -Duser.home={run_dir / 'kettle-home'}",
    })

    simulator_a: subprocess.Popen | None = None
    simulator_b: subprocess.Popen | None = None
    pan_process: subprocess.Popen | None = None
    try:
        simulator_b = start_simulator(server_python, config_b, SERVER_DIR, run_dir / "source-b.log")
        simulator_a = start_simulator(server_python, config_a, SERVER_DIR, run_dir / "source-a.log")
        await wait_source(endpoint_a, simulator_a, 20)
        await wait_source(endpoint_b, simulator_b, 20)

        pan_log = pan_log_path.open("w", encoding="utf-8")
        pan_process = subprocess.Popen(
            [str(pan), f"-file={runtime_ktr}", "-level=Detailed"],
            cwd=REPO_DIR,
            env=env,
            stdout=pan_log,
            stderr=subprocess.STDOUT,
            start_new_session=True,
        )
        pan_process._test_log = pan_log  # type: ignore[attr-defined]

        deadline = time.monotonic() + float(os.environ.get("OPCUA_GATEWAY_START_TIMEOUT", "120"))
        client: Client | None = None
        namespace_index: int | None = None
        while time.monotonic() < deadline:
            if pan_process.poll() is not None:
                raise RuntimeError(f"Pan exited before gateway startup; log: {pan_log_path}")
            try:
                candidate = Client(gateway, timeout=2.0)
                await asyncio.wait_for(candidate.connect(), timeout=3.0)
                connected = True
                namespace_index = await candidate.get_namespace_index(NAMESPACE_URI)
                await candidate.disconnect()
                connected = False
                client = candidate
                break
            except Exception:
                if locals().get("connected", False):
                    try:
                        await candidate.disconnect()
                    except Exception:
                        pass
                    connected = False
                await asyncio.sleep(0.1)
        if client is None or namespace_index is None:
            raise TimeoutError(f"Pan gateway did not become reachable: {gateway}; log: {pan_log_path}")

        async with client:
            before = await wait_for_snapshot(
                client,
                namespace_index,
                lambda s: s["SourceA.LastInputAt"] is not None
                and s["SourceB.LastInputAt"] is not None
                and s["SourceA.Freshness"] == "FRESH"
                and s["SourceB.Freshness"] == "FRESH"
                and int(s["SequenceA"]) > 0,
                15,
                "both sources initially FRESH",
            )
            if not isinstance(before["AccelXB"], (float, int)):
                raise AssertionError(f"SourceB should publish a numeric Double: {before}")
            if before["SequenceA.Status"] != "Good" or before["AccelXB.Status"] != "Good":
                raise AssertionError(f"Expected Good target statuses: {before}")
            if int(before["SequenceA"]) == int(before["AccelXB"]):
                raise AssertionError(f"Expected distinguishable source values: {before}")
            initial_b_time = date_key(before["SourceB.LastInputAt"])

            print(f"ENDPOINTS A={endpoint_a} B={endpoint_b} GATEWAY={gateway}")
            print(f"BEFORE {before}")

            stop_owned_process(simulator_a)
            simulator_a = None
            await wait_source_stopped(endpoint_a, 5)
            during = await wait_for_confirmed_stale_a(client, namespace_index, initial_b_time, 12)
            print(f"CONFIRMED_STALE_A {during}")
            stable_outage = await verify_stale_a_stable_while_b_moves(
                client, namespace_index, during, progress_count=4, timeout=5
            )
            print(f"STALE_A_STABLE_WHILE_B_MOVES {stable_outage}")
            if not source_reachable(endpoint_b):
                raise AssertionError("SourceB simulator stopped responding during the A outage")

            simulator_a = start_simulator(server_python, config_a, SERVER_DIR, run_dir / "source-a-restarted.log")
            await wait_source(endpoint_a, simulator_a, 20)
            recovered = await wait_for_snapshot(
                client,
                namespace_index,
                lambda s: s["SourceA.Freshness"] == "FRESH"
                and s["SourceB.Freshness"] == "FRESH"
                and date_key(s["SourceA.LastInputAt"]) != date_key(during["SourceA.LastInputAt"])
                and int(s["SequenceA"]) != int(during["SequenceA"])
                and date_key(s["SourceB.LastInputAt"]) != date_key(stable_outage["SourceB.LastInputAt"]),
                35,
                "A reconnects with a new value while B continues",
            )
            if recovered["SequenceA"] == during["SequenceA"]:
                raise AssertionError(f"A did not publish a new target value after restart: {recovered}")
            if recovered["SequenceA.Status"] != "Good" or recovered["AccelXB.Status"] != "Good":
                raise AssertionError(f"Expected Good target statuses after recovery: {recovered}")
            if not source_reachable(endpoint_b):
                raise AssertionError("SourceB simulator stopped responding during A recovery")
            print(f"RECOVERED {recovered}")

            event_deadline = time.monotonic() + 5
            a_events: list[dict[str, str]] = []
            while time.monotonic() < event_deadline:
                a_events = read_events(event_a)
                if a_events:
                    break
                await asyncio.sleep(0.1)
            print(f"GAP_EVENTS_WHILE_PAN_RUNNING {a_events}")

            # putError() rows travel through PDI's error rowset when the source
            # step finishes. Wait for its dedicated sink to drain and close,
            # then stop the long-running server step gracefully.
            await wait_for_pan_log_marker(
                pan_process,
                pan_log_path,
                "Reconnect Events A.0 - Finished processing",
                timeout=150,
            )

        # Leave the OPC UA client context before stopping the gateway so the
        # client closes its session cleanly and does not report a dead socket.
        stop_owned_process(
            pan_process, graceful_timeout=30, graceful_signal=signal.SIGINT
        )
        pan_process = None

        a_events = read_events(event_a)
        print(f"GAP_EVENTS_AFTER_PAN_STOP {a_events}")
        outage_events = [e for e in a_events if e.get("event_code") == "OPCUA_GAP_CONNECTION_OUTAGE"]
        if len(outage_events) != 1:
            raise AssertionError(
                f"Expected one A reconnect gap event, found {len(outage_events)} in {a_events}; log={pan_log_path}"
            )
        event = outage_events[0]
        if event.get("event_type") != "CAPTURE_GAP" or event.get("event_step_instance") != "Read SourceA Sequence.0":
            raise AssertionError(f"Unexpected reconnect event identity: {event}")
        if event.get("dropped_trigger_count"):
            raise AssertionError(f"Transport outage must not invent a dropped-trigger count: {event}")
        if read_events(event_b):
            raise AssertionError(f"SourceB unexpectedly emitted a gap event: {read_events(event_b)}")
        pan_log_text = pan_log_path.read_text(encoding="utf-8", errors="replace")
        if "OPC UA connection restored after" not in pan_log_text:
            raise AssertionError(f"Pan log has no reconnect confirmation: {pan_log_path}")
        print(f"GAP_EVENT_A {event}")
        print(f"RESULT_DIR {run_dir}")
    finally:
        stop_owned_process(pan_process)
        stop_owned_process(simulator_a)
        stop_owned_process(simulator_b)


if __name__ == "__main__":
    try:
        asyncio.run(run())
    except Exception as error:
        print(f"FAIL: {error}", file=sys.stderr)
        if LAST_RUN_DIR is not None:
            print(f"RUN_DIR {LAST_RUN_DIR}", file=sys.stderr)
            pan_log = LAST_RUN_DIR / "pan.log"
            if pan_log.is_file():
                print(f"PAN_LOG {pan_log}", file=sys.stderr)
                lines = pan_log.read_text(encoding="utf-8", errors="replace").splitlines()
                print("PAN_LOG_TAIL_BEGIN", file=sys.stderr)
                print("\n".join(lines[-100:]), file=sys.stderr)
                print("PAN_LOG_TAIL_END", file=sys.stderr)
        raise
