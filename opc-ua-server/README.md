# OPC-UA-Testserver für das PDI-Plugin

Dieses Verzeichnis enthält den Python-OPC-UA-Server aus dem Wii-Remote-Adapter. Für PDI-Tests nutzt er die eingebaute synthetische Datenquelle; ein Controller und PostgreSQL sind nicht erforderlich. Der Simulator erzeugt unter anderem eine laufende `Sequence` sowie Beschleunigungs-, Tasten- und Statusknoten.

## Flache Testquelle für den OPC UA Model Server

Für die Model-Server-Beispiele gibt es eine separat startbare, bewusst flache Quelle auf `opc.tcp://127.0.0.1:4846/model-source/`. Sie verwendet keine Machinery-Struktur und ändert weder die bestehende Konfiguration noch laufende Simulatoren. Ihre drei synthetischen Tags liegen unter `Objects/ModelServerTestSource`:

| Tag / NodeId | Typ | Startwert |
|---|---|---|
| `F1035_BKT_TRSP_NR` | String | `SYNTH-BUCKET-0007` |
| `C1040_K01_MAT_KG` | Double | `42.5` |
| `C1040_SHOT_P1_FILL_MM` | Double | `8.25` |

Im Verzeichnis `opc-ua-server/` separat starten:

```bash
uv sync
uv run python tests/support/opcua_model_server_test_source.py --config config.model-server-test.toml
```

Die Eingabeaufforderung bietet `show` und `set TAG WERT`, z. B. `set C1040_K01_MAT_KG 43.5`. Jeder Aufruf ändert nur den angegebenen Tag. Mit `quit` wird ausschließlich diese Testquelle beendet. Der Endpoint bindet an Loopback und ist für lokale Tests vorgesehen.

## Podman unter Windows/WSL

Für den Containerstart aus WSL und den Zugriff aus Spoon unter Windows siehe [Podman-Simulatoranleitung](../docs/podman-opcua-simulator.md). Der Container lauscht auf allen Netzwerkschnittstellen an Port 4841; verwende in Spoon die aktuelle WSL-Adresse als Host im Endpoint. Unter Windows anzeigen:

```powershell
(wsl.exe -d Ubuntu --exec hostname -I).Trim().Split(' ')[0]
```

Im Containerprofil ist anonymer Browse-/Lesezugriff mit `NoSecurity` aktiviert; Schreib- und Methodenaufrufe werden auf Serviceebene abgewiesen. Das ist ausschließlich für lokale Tests vorgesehen.

## OPC-UA-Write-Step testen

Die normalen Simulationswerte werden fortlaufend aktualisiert und sind kein geeigneter Schreibtest. Die Simulation enthält dafür die stabilen Knoten `WriteTestInt32`, `WriteTestBoolean` und `WriteTestString` in einem eigenen Namespace. Diese Knoten sind schreibbar, aber der anonyme Testserver sperrt weiterhin alle Schreibdienste. Für einen Write-Test gibt es deshalb ein separates Profil mit verschlüsselter Username-Anmeldung und ohne anonymen Zugriff. Der authentifizierte Testaccount erhält in dieser isolierten Simulation Vollzugriff; diese Berechtigung ist nur für lokale Tests vorgesehen.

In WSL aus `opc-ua-server/` ein separates Testimage bauen und den Testcontainer starten. Das vorhandene anonyme Containerprofil auf Port 4841 bleibt dabei unangetastet; der Write-Test belegt Hostport 4842. Testkonto und Passwort werden nur an den Containerprozess übergeben, nicht in der Konfiguration oder im Repository gespeichert:

```bash
podman build -t localhost/pdi-opcua-write-test:dev -f Containerfile .
export OPCUA_TEST_USERNAME=pdi-write-test
read -rsp 'Temporary write-test password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
podman run -d --name pdi-opcua-simulator-write-test \
  -p 4842:4841 \
  -v pdi-opcua-write-certs:/app/opcua-certs \
  -v "$PWD/config.podman-write-test.toml:/app/config.toml:ro" \
  -e OPCUA_TEST_USERNAME -e OPCUA_TEST_PASSWORD \
  localhost/pdi-opcua-write-test:dev
unset OPCUA_TEST_PASSWORD
```

Für Pan in derselben Umgebung den Endpoint auf `opc.tcp://localhost:4842/wii/` setzen und den Regression-Runner ausführen:

```bash
export OPCUA_TEST_ENDPOINT='opc.tcp://localhost:4842/wii/'
read -rsp 'Temporary write-test password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
./opc-ua-plugin/scripts/test-pan-write.sh
unset OPCUA_TEST_PASSWORD
```

Für Pan unter Windows die aktuelle WSL-Adresse für den Endpoint verwenden. In PowerShell `OPCUA_TEST_ENDPOINT` und `OPCUA_TEST_PASSWORD` setzen; der Fixture-Benutzername ist `pdi-write-test`. Danach `opc-ua-plugin/scripts/test-pan-write.ps1` ausführen. Beide Runner schreiben das Passwort kurzzeitig in ein isoliertes Kettle-Properties-Verzeichnis, entfernen die Datei nach dem Pan-Lauf und schreiben das Geheimnis nicht in die Transformation oder das Repository. Die Testtransformation kopiert die Writer-Zeilen an Status- und Readback-Zweig. Der Runner prüft drei Typen (`Int32`, `Boolean`, `String`), den Good-Status und den gelesenen Wert/Datentyp. Das Zertifikat ist selbstsigniert; das versionierte Fixture schaltet Trust-All nur für diesen lokalen Test ein.

Container danach stoppen und entfernen:

```bash
podman rm -f pdi-opcua-simulator-write-test
unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
```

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

Bei einem sicheren Endpoint muss die vom Server veröffentlichte `ApplicationUri` identisch mit der URI im `URI-SAN` des Serverzertifikats sein. Der Simulator setzt beide Werte auf `urn:raspberry:wii-remote-adapter:simulator`. `Bad_CertificateUriInvalid` kann deshalb auch beim Browse im **OPC UA Read**-Step auftreten, obwohl die Node-Namespace-URI im Step leer ist: Die Application-URI des Zertifikats ist eine andere Identität und hat nichts mit der Node-Namespace-URI zu tun. `Trust all server certificates` behebt keinen URI-Mismatch.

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
