from __future__ import annotations

import os
import tomllib
from dataclasses import dataclass
from pathlib import Path

from .model import Calibration


@dataclass(frozen=True, slots=True)
class AppConfig:
    adapter_id: str
    source: str
    outputs: frozenset[str]
    device_path: str | None
    device_name_contains: str
    button_device_path: str | None
    button_device_name: str
    simulation_hz: float
    calibration: Calibration
    opcua_endpoint: str
    opcua_namespace: str
    opcua_security_policies: tuple[str, ...]
    opcua_allow_anonymous: bool
    opcua_username: str | None
    opcua_password: str | None
    opcua_certificate_path: Path
    opcua_private_key_path: Path
    postgres_dsn: str
    postgres_batch_size: int
    postgres_flush_seconds: float


def load_config(path: str | Path) -> AppConfig:
    config_path = Path(path).expanduser().resolve()
    with config_path.open("rb") as file:
        raw = tomllib.load(file)

    adapter = raw.get("adapter", {})
    source = raw.get("source", {})
    calibration = raw.get("calibration", {})
    opcua = raw.get("opcua", {})
    postgres = raw.get("postgres", {})

    dsn = os.environ.get("WII_POSTGRES_DSN", postgres.get("dsn", ""))
    outputs = frozenset(adapter.get("outputs", ["opcua", "postgres"]))
    unknown_outputs = outputs - {"opcua", "postgres"}
    if unknown_outputs:
        raise ValueError(f"Unknown outputs: {', '.join(sorted(unknown_outputs))}")
    if "postgres" in outputs and not dsn:
        raise ValueError(
            "PostgreSQL output requires WII_POSTGRES_DSN or postgres.dsn"
        )

    supported_security_policies = {
        "NoSecurity",
        "Basic256Sha256_Sign",
        "Basic256Sha256_SignAndEncrypt",
        "Aes128Sha256RsaOaep_Sign",
        "Aes128Sha256RsaOaep_SignAndEncrypt",
        "Aes256Sha256RsaPss_Sign",
        "Aes256Sha256RsaPss_SignAndEncrypt",
    }
    security_policies = tuple(opcua.get("security_policies", ["NoSecurity"]))
    unsupported_policies = set(security_policies) - supported_security_policies
    if not security_policies or unsupported_policies:
        raise ValueError(
            "Unsupported or empty OPC UA security_policies: "
            + ", ".join(sorted(unsupported_policies or {"<empty>"}))
        )
    allow_anonymous = bool(opcua.get("allow_anonymous", True))
    username = os.environ.get("OPCUA_TEST_USERNAME") or None
    password = os.environ.get("OPCUA_TEST_PASSWORD") or None
    if (username is None) != (password is None):
        raise ValueError("Set both OPCUA_TEST_USERNAME and OPCUA_TEST_PASSWORD, or neither")
    if username is not None and "NoSecurity" in security_policies:
        raise ValueError(
            "Username/password authentication cannot be exposed on a NoSecurity endpoint. "
            "Remove NoSecurity from opcua.security_policies."
        )
    if not allow_anonymous and username is None:
        raise ValueError("allow_anonymous=false requires OPCUA_TEST_USERNAME and OPCUA_TEST_PASSWORD")
    config_dir = config_path.parent
    certificate_path = (config_dir / opcua.get("certificate_path", "opcua-certs/server.der")).resolve()
    private_key_path = (config_dir / opcua.get("private_key_path", "opcua-certs/server-key.pem")).resolve()
    if certificate_path == private_key_path:
        raise ValueError("OPC UA certificate and private key paths must be different")

    return AppConfig(
        adapter_id=adapter.get("id", "raspberry-wii-01"),
        source=source.get("type", "simulator"),
        outputs=outputs,
        device_path=source.get("device_path"),
        device_name_contains=source.get(
            "device_name_contains", "Nintendo Wii Remote Accelerometer"
        ),
        button_device_path=source.get("button_device_path"),
        button_device_name=source.get(
            "button_device_name", "Nintendo Wii Remote"
        ),
        simulation_hz=float(source.get("simulation_hz", 100.0)),
        calibration=Calibration(
            offset_x=float(calibration.get("offset_x", 0.0)),
            offset_y=float(calibration.get("offset_y", 0.0)),
            offset_z=float(calibration.get("offset_z", 0.0)),
            scale_x=float(calibration.get("scale_x", 1.0)),
            scale_y=float(calibration.get("scale_y", 1.0)),
            scale_z=float(calibration.get("scale_z", 1.0)),
        ),
        opcua_endpoint=opcua.get("endpoint", "opc.tcp://0.0.0.0:4841/wii/"),
        opcua_namespace=opcua.get(
            "namespace", "urn:raspberry:wii-remote-adapter"
        ),
        opcua_security_policies=security_policies,
        opcua_allow_anonymous=allow_anonymous,
        opcua_username=username,
        opcua_password=password,
        opcua_certificate_path=certificate_path,
        opcua_private_key_path=private_key_path,
        postgres_dsn=dsn,
        postgres_batch_size=int(postgres.get("batch_size", 100)),
        postgres_flush_seconds=float(postgres.get("flush_seconds", 1.0)),
    )
