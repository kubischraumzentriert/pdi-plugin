from __future__ import annotations

import hashlib
import hmac
import logging
import os
from pathlib import Path
from urllib.parse import urlparse

from asyncua import ua
from asyncua.crypto.cert_gen import setup_self_signed_certificate
from asyncua.crypto.permission_rules import SimpleRoleRuleset, USER_TYPES
from asyncua.server.user_managers import User, UserManager, UserRole
from cryptography.x509.oid import ExtendedKeyUsageOID

from .config import AppConfig

LOGGER = logging.getLogger(__name__)
_PBKDF2_ITERATIONS = 310_000
SIMULATOR_APPLICATION_URI = "urn:raspberry:wii-remote-adapter:simulator"


class SimulatorPermissionRuleset(SimpleRoleRuleset):
    """Allow anonymous browsing and reads while denying write and call services."""

    _anonymous_allowed = {
        ua.NodeId(type_id)
        for type_id in USER_TYPES
        if type_id
        not in {
            ua.ObjectIds.WriteRequest_Encoding_DefaultBinary,
            ua.ObjectIds.CallRequest_Encoding_DefaultBinary,
        }
    }

    def check_validity(self, user, action_type_id, body):
        if user.role is UserRole.Anonymous:
            return action_type_id in self._anonymous_allowed
        if user.role is UserRole.User:
            # Authenticated users get full access in this local simulator so
            # the OPC UA Write step can exercise writable test variables.
            return True
        return super().check_validity(user, action_type_id, body)


class SimulatorUserManager(UserManager):
    """Environment-configured simulator account with an in-memory password verifier."""

    def __init__(self, config: AppConfig) -> None:
        self.allow_anonymous = config.opcua_allow_anonymous
        self.username = config.opcua_username
        self._salt = os.urandom(16)
        self._password_hash = (
            hashlib.pbkdf2_hmac(
                "sha256",
                config.opcua_password.encode("utf-8"),
                self._salt,
                _PBKDF2_ITERATIONS,
            )
            if config.opcua_password is not None
            else None
        )

    def get_user(self, iserver, username=None, password=None, certificate=None):
        if username is None:
            return User(role=UserRole.Anonymous) if self.allow_anonymous else None
        if self.username is None or self._password_hash is None or password is None:
            LOGGER.warning("OPC UA username authentication denied: account or password is not configured")
            return None
        if not hmac.compare_digest(str(username).encode("utf-8"), self.username.encode("utf-8")):
            LOGGER.warning("OPC UA username authentication denied: username did not match configured account")
            return None
        candidate = hashlib.pbkdf2_hmac(
            "sha256", str(password).encode("utf-8"), self._salt, _PBKDF2_ITERATIONS
        )
        if hmac.compare_digest(candidate, self._password_hash):
            LOGGER.info("OPC UA username authentication accepted")
            return User(role=UserRole.User, name=self.username)
        LOGGER.warning("OPC UA username authentication denied: password did not match configured account")
        return None


async def configure_opcua_security(server, config: AppConfig) -> None:
    # OPC UA requires the advertised ApplicationUri to match the URI SAN in
    # the application instance certificate. Keep both values on this constant.
    await server.set_application_uri(SIMULATOR_APPLICATION_URI)
    policies = [getattr(ua.SecurityPolicyType, name) for name in config.opcua_security_policies]
    server.set_security_policy(
        policies,
        permission_ruleset=SimulatorPermissionRuleset(),
    )

    tokens = []
    if config.opcua_allow_anonymous:
        tokens.append(ua.AnonymousIdentityToken)
    if config.opcua_username is not None:
        tokens.append(ua.UserNameIdentityToken)
    server.set_identity_tokens(tokens)
    server.iserver.set_user_manager(SimulatorUserManager(config))

    if any(name != "NoSecurity" for name in config.opcua_security_policies):
        config.opcua_certificate_path.parent.mkdir(parents=True, exist_ok=True)
        config.opcua_private_key_path.parent.mkdir(parents=True, exist_ok=True)
        endpoint_host = urlparse(config.opcua_endpoint).hostname or "localhost"
        await setup_self_signed_certificate(
            config.opcua_private_key_path,
            config.opcua_certificate_path,
            SIMULATOR_APPLICATION_URI,
            endpoint_host,
            [ExtendedKeyUsageOID.SERVER_AUTH],
            {"countryName": "DE", "organizationName": "Local OPC UA Simulator"},
        )
        if os.name == "posix":
            os.chmod(config.opcua_private_key_path, 0o600)
        await server.load_certificate(config.opcua_certificate_path)
        await server.load_private_key(config.opcua_private_key_path)

    LOGGER.info(
        "OPC UA security enabled; policies=%s, anonymous=%s, username_auth=%s",
        ",".join(config.opcua_security_policies),
        config.opcua_allow_anonymous,
        config.opcua_username is not None,
    )
