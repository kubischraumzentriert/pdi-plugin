#!/usr/bin/env python3
"""Run synthetic R/HTTP and PDI Pan regressions for the example."""

from __future__ import annotations

import json
import os
import secrets
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen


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


def run_checked(command: list[str], env: dict[str, str], label: str, secret_values: tuple[str, ...] = ()) -> subprocess.CompletedProcess[str]:
    result = subprocess.run(command, env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
    output = result.stdout
    for secret in secret_values:
        if secret:
            output = output.replace(secret, "<redacted>")
    if result.returncode != 0:
        raise RuntimeError(f"{label} failed (exit {result.returncode}):\n{output[-3000:]}")
    return subprocess.CompletedProcess(result.args, result.returncode, output, None)


def run_pan(ktr: Path, output_prefix: Path, env: dict[str, str], params: dict[str, str]) -> tuple[str, list[Path]]:
    command = [str(RUNTIME / "pan.sh"), f"-file:{ktr}", f"-param:OUTPUT_FILE={output_prefix}", "-level:Basic"]
    command.extend(f"-param:{name}={value}" for name, value in params.items())
    result = subprocess.run(command, env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
    output = result.stdout
    for secret in (env.get("PPORDERHEAD_TEST_USER", ""), env.get("PPORDERHEAD_TEST_PASSWORD", "")):
        if secret:
            output = output.replace(secret, "<redacted>")
    files = sorted(output_prefix.parent.glob(output_prefix.name + "*.json"))
    return output, files


def parse_json_output(files: list[Path]) -> dict[str, object] | None:
    populated = [path for path in files if path.stat().st_size]
    if not populated:
        return None
    return json.loads(populated[0].read_text(encoding="utf-8"))


def main() -> None:
    if not (RUNTIME / "pan.sh").is_file() or not (JAVA_HOME / "bin" / "java").is_file():
        raise RuntimeError("PDI Pan and the local Java 11 runtime are required; see README.md for environment overrides")

    user = secrets.token_urlsafe(18)
    password = secrets.token_urlsafe(24)
    port = free_port()
    endpoint = f"http://127.0.0.1:{port}"
    env = os.environ.copy()
    env["PPORDERHEAD_TEST_USER"] = user
    env["PPORDERHEAD_TEST_PASSWORD"] = password
    env["JAVA_HOME"] = str(JAVA_HOME)
    env["PATH"] = str(JAVA_HOME / "bin") + os.pathsep + env.get("PATH", "")

    simulator = subprocess.Popen(
        [sys.executable, str(HERE / "server.py"), "--port", str(port)],
        env=env,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
    )
    try:
        wait_for_port(port, simulator)
        with tempfile.TemporaryDirectory(prefix="pdi-http-test-") as temporary_name:
            temporary = Path(temporary_name)
            os.chmod(temporary, 0o700)

            r_env = env.copy()
            if not r_env.get("R_LIBS_USER"):
                local_library = REPO.parent / "work" / "r-library"
                if local_library.is_dir():
                    r_env["R_LIBS_USER"] = str(local_library)
            rscript = os.environ.get("RSCRIPT", "Rscript")
            for mode in ("valid", "missing", "wrong"):
                result = run_checked(
                    [rscript, str(HERE / "reference-fetch.R"), endpoint, "2025-10-01", mode],
                    r_env,
                    f"R reference ({mode} auth)",
                    (user, password),
                )
                if mode == "valid" and ("HTTP status: 200" not in result.stdout or "000002172889" not in result.stdout or "PASS:" not in result.stdout):
                    raise AssertionError("R reference did not verify both synthetic order headers")
                if mode != "valid" and "HTTP status: 401" not in result.stdout:
                    raise AssertionError(f"R reference did not reject {mode} credentials")
            print("PASS R reference: POST/query/Accept/empty body, two headers, leading zeros, null and 401 auth cases")

            properties_home = temporary / "kettle-home"
            kettle_dir = properties_home / ".kettle"
            kettle_dir.mkdir(parents=True, mode=0o700)
            properties_file = kettle_dir / "kettle.properties"
            properties_file.write_text(f"PPORDERHEAD_USER={user}\nPPORDERHEAD_PASSWORD={password}\n", encoding="utf-8")
            os.chmod(properties_file, 0o600)
            pan_env = env.copy()
            pan_env["KETTLE_HOME"] = str(properties_home)

            subprocess.run([sys.executable, str(HERE / "create_ktrs.py"), "--scenario", "valid"], check=True, env=env)
            output_prefix = temporary / "rest-orders"
            rest_log, rest_files = run_pan(
                HERE / "rest-client-to-json-input.ktr",
                output_prefix,
                pan_env,
                {
                    "PPORDERHEAD_ENDPOINT": endpoint,
                    "PPORDERHEAD_CLIENT": "501",
                    "PPORDERHEAD_START": "2025-10-01",
                },
            )
            if "ERROR" in rest_log or "Transformation detected one or more steps with errors" in rest_log:
                raise AssertionError(f"REST Client Pan flow failed:\n{rest_log[-3000:]}")
            result_json = parse_json_output(rest_files)
            if not result_json or result_json.get("head") is None or len(result_json["head"]) != 2:  # type: ignore[arg-type]
                raise AssertionError(f"REST Client Pan output did not contain two rows: {rest_files}")
            rows = result_json["head"]
            assert isinstance(rows, list)
            if rows[0].get("aufnr") != "000002172889" or rows[0].get("optional_note", "not-null") is not None:
                raise AssertionError("PDI JSON Input lost leading zeros or the optional null")
            expected_response = (HERE / "fixtures" / "valid.json").read_text(encoding="utf-8")
            if rows[0].get("response_json") != expected_response:
                raise AssertionError("The complete response_json did not pass through unchanged")
            print("PASS Pan REST Client -> response_json -> JSON Input: 2 rows, leading zero string and null verified")

            for scenario in ("valid", "empty-head", "invalid-json", "missing-head", "wrong-head"):
                subprocess.run([sys.executable, str(HERE / "create_ktrs.py"), "--scenario", scenario], check=True, env=env)
                prefix = temporary / f"fixture-{scenario}"
                log, files = run_pan(HERE / "json-input-fixture.ktr", prefix, pan_env, {})
                errors = "ERROR" in log or "Transformation detected one or more steps with errors" in log
                output_json = parse_json_output(files)
                if scenario == "valid":
                    if errors or not output_json or not isinstance(output_json.get("head"), list) or len(output_json["head"]) != 2:
                        raise AssertionError("Valid JSON fixture did not produce exactly two rows")
                elif scenario == "empty-head":
                    if errors or output_json is not None:
                        raise AssertionError(f"head:[] should complete without errors and produce zero rows; files={files}, errors={errors}")
                    if "Step JSON Input.0 ended successfully, processed 0 lines" not in log:
                        raise AssertionError("Pan log did not prove zero rows from empty head")
                elif scenario in ("invalid-json", "missing-head", "wrong-head"):
                    if not errors:
                        raise AssertionError(f"{scenario} was accepted as an empty result")
                print(f"PASS Pan JSON Input fixture: {scenario}")
            subprocess.run([sys.executable, str(HERE / "create_ktrs.py"), "--scenario", "valid"], check=True, env=env)

            # A deliberately credential-free call proves 401 is not turned into
            # successful zero rows by the REST step chain.
            missing_home = temporary / "missing-auth-home"
            (missing_home / ".kettle").mkdir(parents=True)
            (missing_home / ".kettle" / "kettle.properties").write_text("PPORDERHEAD_USER=\nPPORDERHEAD_PASSWORD=\n", encoding="utf-8")
            os.chmod(missing_home / ".kettle" / "kettle.properties", 0o600)
            missing_env = pan_env.copy()
            missing_env["KETTLE_HOME"] = str(missing_home)
            subprocess.run([sys.executable, str(HERE / "create_ktrs.py"), "--scenario", "valid"], check=True, env=env)
            missing_log, missing_files = run_pan(
                HERE / "rest-client-to-json-input.ktr", temporary / "missing-auth", missing_env,
                {"PPORDERHEAD_ENDPOINT": endpoint, "PPORDERHEAD_CLIENT": "501", "PPORDERHEAD_START": "2025-10-01"},
            )
            if "ERROR" not in missing_log or (parse_json_output(missing_files) or {}).get("head"):
                raise AssertionError("REST Client did not fail clearly for missing credentials")
            print("PASS Pan REST Client: missing credentials fail; no empty-result success")

            wrong_home = temporary / "wrong-auth-home"
            (wrong_home / ".kettle").mkdir(parents=True)
            (wrong_home / ".kettle" / "kettle.properties").write_text(f"PPORDERHEAD_USER={user}\nPPORDERHEAD_PASSWORD={password}.wrong\n", encoding="utf-8")
            os.chmod(wrong_home / ".kettle" / "kettle.properties", 0o600)
            wrong_env = pan_env.copy()
            wrong_env["KETTLE_HOME"] = str(wrong_home)
            wrong_log, wrong_files = run_pan(
                HERE / "rest-client-to-json-input.ktr", temporary / "wrong-auth", wrong_env,
                {"PPORDERHEAD_ENDPOINT": endpoint, "PPORDERHEAD_CLIENT": "501", "PPORDERHEAD_START": "2025-10-01"},
            )
            if "ERROR" not in wrong_log or (parse_json_output(wrong_files) or {}).get("head"):
                raise AssertionError("REST Client did not fail clearly for wrong credentials")
            print("PASS Pan REST Client: wrong credentials fail; no empty-result success")

    finally:
        simulator.terminate()
        try:
            server_output, _ = simulator.communicate(timeout=5)
        except subprocess.TimeoutExpired:
            simulator.kill()
            server_output, _ = simulator.communicate()

    events = [json.loads(line) for line in server_output.splitlines() if line.startswith("{")]
    if len(events) < 6:
        raise AssertionError("Simulator did not observe the expected R and Pan HTTP requests")
    if any(user in line or password in line for line in server_output.splitlines()):
        raise AssertionError("Simulator output included a credential value")
    if not all({"method", "path", "query", "accept", "body_bytes", "auth_present", "auth_valid"}.issubset(event) for event in events):
        raise AssertionError("Simulator request evidence is incomplete")
    if not all(event["method"] == "POST" and event["path"] == "/ddk/solunio" and event["accept"] == "application/json" and event["body_bytes"] == 0 for event in events):
        raise AssertionError("A request differed from POST /ddk/solunio, Accept JSON, or empty body")
    if not all(event["query"].get("method") == "READ_PPORDERHEAD" and event["query"].get("SAP-CLIENT") == "501" and event["query"].get("IV_GSTRP") == "2025-10-01" for event in events):
        raise AssertionError("A request changed the synthetic method, client, or date query")
    auth_order = [(event["auth_present"], event["auth_valid"]) for event in events]
    if auth_order != [(True, True), (False, False), (True, False), (True, True), (False, False), (True, False)]:
        raise AssertionError(f"Unexpected auth request sequence (presence/validity booleans only): {auth_order}")
    print(f"Observed {len(events)} sanitized simulator requests; R and Pan both sent valid Basic credentials on the first request.")
    print("No real endpoint or credentials were used.")


if __name__ == "__main__":
    main()
