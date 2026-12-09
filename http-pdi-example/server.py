#!/usr/bin/env python3
"""Loopback-only simulator for the PPORDERHEAD HTTP request shape."""

from __future__ import annotations

import argparse
import base64
import hmac
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit


ROOT = Path(__file__).resolve().parent
FIXTURES = ROOT / "fixtures"
EXPECTED_PATH = "/ddk/solunio"
EXPECTED_QUERY = {"method": "READ_PPORDERHEAD", "SAP-CLIENT": "501"}


class SimulatorHandler(BaseHTTPRequestHandler):
    server_version = "PPOrderHeadSimulator/1.0"

    def log_message(self, _format: str, *_args: object) -> None:
        # Never let BaseHTTPRequestHandler print request headers or credentials.
        return

    def do_POST(self) -> None:
        parts = urlsplit(self.path)
        query = parse_qs(parts.query, keep_blank_values=True)
        expected_user = os.environ.get("PPORDERHEAD_TEST_USER", "")
        expected_password = os.environ.get("PPORDERHEAD_TEST_PASSWORD", "")
        auth_header = self.headers.get("Authorization", "")
        auth_present = auth_header.startswith("Basic ")
        auth_valid = self._valid_basic_auth(auth_header, expected_user, expected_password)
        body_length = int(self.headers.get("Content-Length", "0") or "0")
        body = self.rfile.read(body_length)

        event = {
            "method": "POST",
            "path": parts.path,
            "query": {key: values[-1] for key, values in sorted(query.items())},
            "accept": self.headers.get("Accept", ""),
            "body_bytes": len(body),
            "auth_present": auth_present,
            "auth_valid": auth_valid,
        }
        print(json.dumps(event, sort_keys=True), flush=True)

        if not auth_valid:
            self.send_response(401)
            self.send_header("WWW-Authenticate", 'Basic realm="PDI PPORDERHEAD simulator"')
            self.send_header("Content-Length", "0")
            self.end_headers()
            return

        if parts.path != EXPECTED_PATH or not self._valid_query(query):
            self._send_json(400, {"error": "Unexpected request path or query"})
            return
        if self.headers.get("Accept", "") != "application/json":
            self._send_json(406, {"error": "Accept must be application/json"})
            return
        if body:
            self._send_json(400, {"error": "Request body must be empty"})
            return

        scenario = self.server.scenario  # type: ignore[attr-defined]
        fixture = FIXTURES / f"{scenario}.json"
        self._send_bytes(200, fixture.read_bytes(), "application/json; charset=utf-8")

    @staticmethod
    def _valid_basic_auth(header: str, username: str, password: str) -> bool:
        if not username or not password or not header.startswith("Basic "):
            return False
        try:
            decoded = base64.b64decode(header[6:], validate=True).decode("utf-8")
        except (ValueError, UnicodeDecodeError):
            return False
        expected = f"{username}:{password}"
        return hmac.compare_digest(decoded, expected)

    @staticmethod
    def _valid_query(query: dict[str, list[str]]) -> bool:
        return all(query.get(key) == [value] for key, value in EXPECTED_QUERY.items()) and len(query.get("IV_GSTRP", [])) == 1

    def _send_json(self, status: int, value: object) -> None:
        self._send_bytes(status, json.dumps(value).encode("utf-8"), "application/json; charset=utf-8")

    def _send_bytes(self, status: int, body: bytes, content_type: str) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=18761)
    parser.add_argument("--scenario", choices=("valid", "valid-changed", "empty-head", "invalid-json", "missing-head", "wrong-head"), default="valid")
    args = parser.parse_args()
    if not os.environ.get("PPORDERHEAD_TEST_USER") or not os.environ.get("PPORDERHEAD_TEST_PASSWORD"):
        parser.error("Set PPORDERHEAD_TEST_USER and PPORDERHEAD_TEST_PASSWORD at runtime")

    fixture = FIXTURES / f"{args.scenario}.json"
    if not fixture.is_file():
        parser.error(f"Scenario fixture does not exist: {fixture.name}")

    server = ThreadingHTTPServer(("127.0.0.1", args.port), SimulatorHandler)
    server.scenario = args.scenario  # type: ignore[attr-defined]
    print(f"Simulator listening on http://127.0.0.1:{args.port}{EXPECTED_PATH} (scenario={args.scenario})", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
