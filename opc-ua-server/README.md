# OPC-UA-Testserver für das PDI-Plugin

Dieses Verzeichnis enthält den Python-OPC-UA-Server aus dem Wii-Remote-Adapter. Für PDI-Tests nutzt er die eingebaute synthetische Datenquelle; ein Controller und PostgreSQL sind nicht erforderlich. Der Simulator erzeugt unter anderem eine laufende `Sequence` sowie Beschleunigungs-, Tasten- und Statusknoten.

## Podman unter Windows/WSL

Für den Containerstart aus WSL und den Zugriff aus Spoon unter Windows siehe [Podman-Simulatoranleitung](../docs/podman-opcua-simulator.md). Der Container lauscht auf allen Netzwerkschnittstellen an Port 4841; verwende in Spoon die aktuelle WSL-Adresse als Host im Endpoint. Unter Windows anzeigen:

```powershell
(wsl.exe -d Ubuntu --exec hostname -I).Trim().Split(' ')[0]
```

Im Containerprofil ist anonymer Browse-/Lesezugriff mit `NoSecurity` aktiviert; Schreib- und Methodenaufrufe werden auf Serviceebene abgewiesen. Das ist ausschließlich für lokale Tests vorgesehen.

## Installation und anonymer Start

Voraussetzung ist Python 3.11 oder neuer und `uv`. Im Verzeichnis `opc-ua-server/` funktionieren die Befehle auf Windows und Linux:

```sh
uv sync
uv run wii-remote-adapter --config config.pdi-test.toml
```

Unter Windows PowerShell vom Repository-Hauptverzeichnis aus starten:

```powershell
Set-Location .\opc-ua-server
uv sync
uv run wii-remote-adapter --config .\config.pdi-test.toml
```

Unter Linux:

```sh
cd opc-ua-server
uv sync
uv run wii-remote-adapter --config config.pdi-test.toml
```

Standard-Endpunkt für den manuellen lokalen Start: `opc.tcp://localhost:4841/wii/`; Namespace-URI: `urn:raspberry:wii-remote-adapter`. Die Beispielkonfiguration startet anonym mit `NoSecurity`, passend zum bisherigen lokalen PDI-Test. Anonyme Sessions erhalten nur Lese-/Browse-Dienste, keine OPC-UA-Schreib- oder Methodenaufrufe.

## Username/Passwort und Verschlüsselung einschalten

1. Server mit `Ctrl+C` stoppen.
2. In `config.pdi-test.toml` unter `[opcua]` das Profil setzen:

   ```toml
   security_policies = ["Basic256Sha256_SignAndEncrypt"]
   allow_anonymous = false
   certificate_path = "opcua-certs/server.der"
   private_key_path = "opcua-certs/server-key.pem"
   ```

3. Benutzername und Passwort nur in der Prozessumgebung setzen, nicht in TOML oder Git. Auf Windows PowerShell:

   ```powershell
   $env:OPCUA_TEST_USERNAME = 'opcua-test'
   $securePassword = Read-Host -Prompt 'Simulator password' -AsSecureString
   $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
   try {
       $env:OPCUA_TEST_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
       uv run wii-remote-adapter --config .\config.pdi-test.toml
   } finally {
       [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
       Remove-Item Env:OPCUA_TEST_USERNAME, Env:OPCUA_TEST_PASSWORD -ErrorAction SilentlyContinue
   }
   ```

   Auf Linux Bash:

   ```sh
   export OPCUA_TEST_USERNAME='opcua-test'
   read -rsp 'Simulator password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
   uv run wii-remote-adapter --config config.pdi-test.toml
   unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
   ```

   Beide Variablen müssen gesetzt sein. `OPCUA_TEST_PASSWORD` wird nicht protokolliert oder in einer Datei gespeichert. Der Server vergleicht den Benutzernamen und einen PBKDF2-HMAC-SHA256-Verifier.

4. Beim ersten Start werden `opcua-certs/server.der` und `opcua-certs/server-key.pem` erzeugt. Unter POSIX wird der private Schlüssel auf Modus `0600` gesetzt. Unter Windows gelten die ACLs des übergeordneten Verzeichnisses; teile den privaten Schlüssel nicht. `opcua-certs/` wird von Git ignoriert.

   Im PDI-Step dieselbe Policy (`Basic256Sha256`), den Modus `SignAndEncrypt`, den Benutzernamen und das Serverzertifikat `opc-ua-server/opcua-certs/server.der` angeben. Im Schritt ist die lokale Kopie dieses Pfades relativ zum Verzeichnis des geklonten Repositories zu verstehen.

NoSecurity wird nie zusammen mit Username/Passwort angeboten, um Kennwörter nicht über einen ungeschützten Kanal zu senden. Weitere Server-Policies stehen in `src/wii_adapter/config.py` und können in `security_policies` einzeln aktiviert werden.

## Anonymen Modus wiederherstellen

Server stoppen und im `[opcua]`-Block `security_policies = ["NoSecurity"]` sowie `allow_anonymous = true` setzen. Umgebungsvariablen entfernen:

PowerShell:

```powershell
Remove-Item Env:OPCUA_TEST_USERNAME, Env:OPCUA_TEST_PASSWORD -ErrorAction SilentlyContinue
```

Bash:

```sh
unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
```

## Tests

Im Verzeichnis `opc-ua-server/`:

```sh
uv run python -m unittest discover -s tests
```

Die Windows-Ausführung der Tests und des sicheren Simulatorprofils muss noch separat bestätigt werden.
