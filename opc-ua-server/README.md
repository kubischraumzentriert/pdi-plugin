# OPC-UA-Testserver fuer das PDI-Plugin

Dieses Verzeichnis enthaelt den Python-OPC-UA-Server aus dem Wii-Remote-Adapter. Fuer PDI-Tests nutzt er die eingebaute synthetische Datenquelle; ein Controller und PostgreSQL sind nicht erforderlich. Der Simulator erzeugt unter anderem eine laufende `Sequence` sowie Beschleunigungs-, Tasten- und Statusknoten.

## Installation und anonymer Start

Voraussetzung ist Python 3.11 oder neuer und `uv`. Im Verzeichnis `opc-ua-server/`:

```sh
uv sync
uv run wii-remote-adapter --config config.pdi-test.toml
```

Standard-Endpunkt: `opc.tcp://127.0.0.1:4841/wii/`; Namespace-URI: `urn:raspberry:wii-remote-adapter`. Die Beispielkonfiguration startet anonym mit `NoSecurity`, passend zum bisherigen lokalen PDI-Test.

## Username/Passwort und Verschluesselung einschalten

1. Server mit `Ctrl+C` stoppen.
2. In `config.pdi-test.toml` unter `[opcua]` das Profil setzen:

   ```toml
   security_policies = ["Basic256Sha256_SignAndEncrypt"]
   allow_anonymous = false
   certificate_path = "opcua-certs/server.der"
   private_key_path = "opcua-certs/server-key.pem"
   ```

3. Benutzername und Passwort nur in der Prozessumgebung setzen, nicht in TOML oder Git. Beispiel in Bash:

   ```sh
   export OPCUA_TEST_USERNAME='opcua-test'
   read -rsp 'Simulator password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
   uv run wii-remote-adapter --config config.pdi-test.toml
   ```

   Beide Variablen muessen gesetzt sein. `OPCUA_TEST_PASSWORD` wird nicht protokolliert und nicht in einer Datei gespeichert. Der Server vergleicht den Benutzernamen und einen PBKDF2-HMAC-SHA256-Verifier.

4. Beim ersten Start werden `opcua-certs/server.der` und `opcua-certs/server-key.pem` erzeugt. Der private Schluessel ist mit Dateirechten `0600` geschuetzt. Im PDI-Step dieselbe Policy (`Basic256Sha256`), den Modus `SignAndEncrypt`, den Benutzernamen und das Serverzertifikat `opc-ua-server/opcua-certs/server.der` angeben. Im Schritt ist die lokale Kopie dieses Pfades relativ zum Verzeichnis des geklonten Repositories zu verstehen.

NoSecurity wird nie zusammen mit Username/Passwort angeboten, um Kennworte nicht ueber einen ungeschuetzten Kanal zu senden. Moderne weitere Server-Policies sind in `src/wii_adapter/config.py` aufgefuehrt und koennen in `security_policies` einzeln aktiviert werden.

## Anonymen Modus wiederherstellen

Server stoppen, im `[opcua]`-Block `security_policies = ["NoSecurity"]` und `allow_anonymous = true` setzen und die Zugangsdaten aus der aktuellen Shell entfernen:

```sh
unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
```

Zertifikate und private Schluessel nicht committen. `opcua-certs/` wird durch `.gitignore` ausgeschlossen.
