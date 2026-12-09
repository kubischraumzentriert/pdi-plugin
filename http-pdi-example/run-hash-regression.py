#!/usr/bin/env python3
"""Exercise the standard-step SQLite SHA-256 deduplication KTR with Pan."""

from __future__ import annotations

import json
import os
import secrets
import socket
import sqlite3
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path


HERE = Path(__file__).resolve().parent
REPO = HERE.parent
RUNTIME = REPO.parent / "work" / "pdi-runtime" / "data-integration"
JAVA_HOME = REPO.parent / "work" / "tools" / "java11"


def free_port() -> int:
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return int(sock.getsockname()[1])


def wait_for_port(port: int, process: subprocess.Popen[str]) -> None:
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError("Simulator exited before it started listening")
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=0.2):
                return
        except OSError:
            time.sleep(0.05)
    raise TimeoutError("Simulator did not open its loopback port")


def start_simulator(scenario: str, user: str, password: str) -> tuple[subprocess.Popen[str], int]:
    port = free_port()
    env = os.environ.copy()
    env.update(PPORDERHEAD_TEST_USER=user, PPORDERHEAD_TEST_PASSWORD=password)
    process = subprocess.Popen(
        [sys.executable, str(HERE / "server.py"), "--port", str(port), "--scenario", scenario],
        env=env,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
    )
    wait_for_port(port, process)
    return process, port


def stop_simulator(process: subprocess.Popen[str]) -> str:
    process.terminate()
    try:
        output, _ = process.communicate(timeout=5)
    except subprocess.TimeoutExpired:
        process.kill()
        output, _ = process.communicate()
    return output


def run_pan(ktr: Path, temporary: Path, name: str, endpoint: str, state_db: Path, kettle_home: Path, user: str, password: str) -> tuple[dict[str, object] | None, str]:
    output_prefix = temporary / name
    env = os.environ.copy()
    env["JAVA_HOME"] = str(JAVA_HOME)
    env["PATH"] = str(JAVA_HOME / "bin") + os.pathsep + env.get("PATH", "")
    env["KETTLE_HOME"] = str(kettle_home)
    command = [
        str(RUNTIME / "pan.sh"), f"-file:{ktr}", f"-param:OUTPUT_FILE={output_prefix}",
        f"-param:PPORDERHEAD_ENDPOINT={endpoint}", "-param:PPORDERHEAD_CLIENT=501",
        "-param:PPORDERHEAD_START=2025-10-01", f"-param:STATE_DB={state_db}", "-level:Basic",
    ]
    process = subprocess.Popen(command, env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    log_lines: list[str] = []
    assert process.stdout is not None
    timer = threading.Timer(45, process.kill)
    timer.start()
    try:
        for line in process.stdout:
            safe_line = line.replace(user, "<redacted>").replace(password, "<redacted>")
            log_lines.append(safe_line)
            print(safe_line, end="", flush=True)
    finally:
        timer.cancel()
    return_code = process.wait()
    log = "".join(log_lines)
    if return_code != 0 or "ERROR" in log or "Transformation detected one or more steps with errors" in log:
        raise RuntimeError(f"Pan {name} failed (exit {return_code}):\n{log[-4000:]}")
    files = sorted(temporary.glob(name + "*.json"))
    populated = [path for path in files if path.stat().st_size]
    if len(populated) > 1:
        raise AssertionError(f"Pan {name} produced multiple JSON files: {populated}")
    payload = json.loads(populated[0].read_text(encoding="utf-8")) if populated else None
    return payload, log


def changes(payload: dict[str, object] | None) -> list[dict[str, object]]:
    if payload is None:
        return []
    rows = payload.get("changes")
    if not isinstance(rows, list):
        raise AssertionError(f"Pan JSON output is missing changes array: {payload}")
    return rows


def run_scenario(scenario: str, passes: tuple[str, ...], user: str, password: str, ktr: Path, temporary: Path, state_db: Path, kettle_home: Path) -> tuple[list[dict[str, object]], str]:
    simulator, port = start_simulator(scenario, user, password)
    outputs: list[dict[str, object]] = []
    try:
        endpoint = f"http://127.0.0.1:{port}"
        for name in passes:
            print(f"Running Pan scenario {scenario}/{name}", flush=True)
            payload, _log = run_pan(ktr, temporary, name, endpoint, state_db, kettle_home, user, password)
            outputs.extend(changes(payload))
    finally:
        simulator_output = stop_simulator(simulator)
    events = [json.loads(line) for line in simulator_output.splitlines() if line.startswith("{")]
    if len(events) != len(passes) or not all(event.get("auth_valid") is True for event in events):
        raise AssertionError(f"Expected {len(passes)} valid authenticated requests for {scenario}; got sanitized events {events}")
    if user in simulator_output or password in simulator_output:
        raise AssertionError("Simulator output included a credential value")
    return outputs, simulator_output


def main() -> None:
    if not (RUNTIME / "pan.sh").is_file() or not (JAVA_HOME / "bin" / "java").is_file():
        raise RuntimeError("PDI Pan and the local Java 11 runtime are required; see README.md")

    subprocess.run([sys.executable, str(HERE / "create_hash_ktr.py")], check=True)
    user = secrets.token_urlsafe(18)
    password = secrets.token_urlsafe(24)

    with tempfile.TemporaryDirectory(prefix="pdi-http-hash-") as temporary_name:
        temporary = Path(temporary_name)
        os.chmod(temporary, 0o700)
        state_db = temporary / "state.sqlite"
        with sqlite3.connect(state_db) as connection:
            connection.executescript((HERE / "state-schema.sql").read_text(encoding="utf-8"))

        kettle_home = temporary / "kettle-home"
        kettle_dir = kettle_home / ".kettle"
        kettle_dir.mkdir(parents=True, mode=0o700)
        properties = kettle_dir / "kettle.properties"
        properties.write_text(f"PPORDERHEAD_USER={user}\nPPORDERHEAD_PASSWORD={password}\n", encoding="utf-8")
        os.chmod(properties, 0o600)

        ktr = HERE / "rest-content-hash-dedup.ktr"
        initial, _ = run_scenario("valid", ("valid-first",), user, password, ktr, temporary, state_db, kettle_home)
        if len(initial) != 2 or initial[0].get("aufnr") != "000002172889" or len(str(initial[0].get("content_sha256", ""))) != 64:
            raise AssertionError(f"First valid snapshot should forward two hashed order rows: {initial}")
        if initial[0].get("optional_note", "not-null") is not None:
            raise AssertionError("Hash KTR changed the optional null field")
        print("PASS Pan first snapshot: 2 new rows forwarded with SHA-256")

        repeated, _ = run_scenario("valid", ("valid-repeat",), user, password, ktr, temporary, state_db, kettle_home)
        if repeated:
            raise AssertionError(f"Identical polling response was forwarded again: {repeated}")
        print("PASS Pan identical poll: 0 rows forwarded")

        modified, _ = run_scenario("valid-changed", ("changed-first",), user, password, ktr, temporary, state_db, kettle_home)
        if len(modified) != 1 or modified[0].get("aufnr") != "000002172889" or modified[0].get("wemng") != 4.5:
            raise AssertionError(f"Changed snapshot should forward only the modified content row: {modified}")
        if modified[0].get("content_sha256") == initial[0].get("content_sha256"):
            raise AssertionError("A relevant field change did not change the digest")
        print("PASS Pan changed poll: 1 modified row forwarded, unchanged row suppressed")

        modified_again, _ = run_scenario("valid-changed", ("changed-repeat",), user, password, ktr, temporary, state_db, kettle_home)
        if modified_again:
            raise AssertionError(f"Repeated changed response was forwarded again: {modified_again}")
        print("PASS Pan repeated changed poll: 0 rows forwarded")

        with sqlite3.connect(state_db) as connection:
            count, distinct_hashes = connection.execute("SELECT COUNT(*), COUNT(DISTINCT content_sha256) FROM processed_content").fetchone()
            changed_count = connection.execute("SELECT COUNT(*) FROM processed_content WHERE wemng = 4.5").fetchone()[0]
        if count != 3 or distinct_hashes != 3 or changed_count != 1:
            raise AssertionError(f"SQLite state is unexpected: count={count}, distinct_hashes={distinct_hashes}, changed={changed_count}")
        print("PASS SQLite schema/state: three unique content fingerprints persisted")

    print("No real endpoint or credentials were used.")


if __name__ == "__main__":
    main()
