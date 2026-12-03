import asyncio
import os
import secrets
import tempfile
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, patch

from wii_adapter.config import load_config
from wii_adapter.opcua_security import (
    SIMULATOR_APPLICATION_URI,
    configure_opcua_security,
)


class FakeInternalServer:
    def set_user_manager(self, user_manager) -> None:
        self.user_manager = user_manager


class FakeOpcUaServer:
    def __init__(self) -> None:
        self.iserver = FakeInternalServer()
        self.application_uri = ""

    def set_security_policy(self, policies, permission_ruleset) -> None:
        self.policies = policies
        self.permission_ruleset = permission_ruleset

    def set_identity_tokens(self, tokens) -> None:
        self.identity_tokens = tokens

    async def set_application_uri(self, application_uri: str) -> None:
        self.application_uri = application_uri

    async def load_certificate(self, path: Path) -> None:
        self.certificate_path = path

    async def load_private_key(self, path: Path) -> None:
        self.private_key_path = path


class OpcUaSecurityTest(unittest.TestCase):
    def test_secure_server_certificate_matches_application_uri(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            config_path = Path(temporary_directory) / "config.toml"
            config_path.write_text(
                """
[adapter]
outputs = ["opcua"]

[source]
type = "simulator"

[opcua]
endpoint = "opc.tcp://127.0.0.1:4842/wii/"
namespace = "urn:example:pdi:write-test"
security_policies = ["Basic256Sha256_SignAndEncrypt"]
allow_anonymous = false
certificate_path = "server.der"
private_key_path = "server-key.pem"
""",
                encoding="utf-8",
            )
            with patch.dict(
                os.environ,
                {
                    "OPCUA_TEST_USERNAME": "pdi-write-test",
                    "OPCUA_TEST_PASSWORD": secrets.token_urlsafe(24),
                },
            ):
                config = load_config(config_path)

            async def configure_server() -> tuple[str, str]:
                server = FakeOpcUaServer()
                async def create_test_files(key_path, certificate_path, *_args) -> None:
                    Path(key_path).write_bytes(b"test private key")
                    Path(certificate_path).write_bytes(b"test certificate")

                with patch(
                    "wii_adapter.opcua_security.setup_self_signed_certificate",
                    new=AsyncMock(side_effect=create_test_files),
                ) as create_certificate:
                    await configure_opcua_security(server, config)
                certificate_uri = create_certificate.await_args.args[2]
                return server.application_uri, certificate_uri

            application_uri, certificate_uri = asyncio.run(configure_server())

        self.assertEqual(SIMULATOR_APPLICATION_URI, application_uri)
        self.assertEqual(application_uri, certificate_uri)


if __name__ == "__main__":
    unittest.main()
