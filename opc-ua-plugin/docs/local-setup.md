# Lokale Entwicklungsumgebung

Das Plugin wird auf Windows und Linux aus derselben Java-Codebasis gebaut. Build- und Installationsskripte verwenden die jeweilige SWT-API aus der lokalen PDI-Installation; der Supportstatus und seine Nachweise stehen in [statusanker.md](../statusanker.md).

Ausführliche Schritte für beide Systeme stehen in [install-from-github.md](install-from-github.md). `PDI_HOME` zeigt auf das Verzeichnis `data-integration`, `PDI_JAVA_HOME` auf ein JDK 11.

## Windows

PowerShell-Skripte und `.bat`-Starter sind verfügbar. Setze `PDI_HOME` und `PDI_JAVA_HOME`, wechsle nach `opc-ua-plugin/` und führe aus:

```powershell
$env:PDI_HOME = 'C:/Pfad/zu/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
.\scripts\build.bat
.\scripts\install-local.bat
```

Spoon vor der Installation vollständig schließen. Ein vorhandener Plugin-Ordner wird als Sicherung erhalten. Spoon anschließend neu starten. Der Start über `spoon.bat` wurde auf der Windows-Entwicklungsinstallation bestätigt; der Plugin-Lauf dort ist noch nicht bestätigt.

## Bisherige lokale Linux-Entwicklungsumgebung

Die folgenden Pfade und Hinweise beschreiben den bisherigen Linux-Arbeitsplatz. Sie sind keine Pflichtpfade für Windows:

| Komponente | Lokaler Pfad |
|---|---|
| Pentaho PDI CE 9.4.0.0-343 | `../../work/pdi-runtime/data-integration` |
| Temurin JDK 11.0.33.1 | `../../work/tools/java11` |
| Apache Maven 3.10.2 | `../../work/tools/maven` |
| PDI-Benutzerprofil | `../../work/pdi-home` |
| Pentaho-Metastore | `../../work/pdi-home/metastore` |
| Beispieltransformationen | `../../work/pdi-transformations` |

Die Werkzeuge liegen außerhalb des Git-Repositories und ändern weder das System-Java noch systemweite Pakete.

### Linux-Build und Installation

```sh
export PDI_HOME="/pfad/zu/data-integration"
export PDI_JAVA_HOME="/pfad/zu/jdk-11"
./scripts/build.sh
./scripts/install-local.sh
```

Das Build-Skript stellt PDI-9.4-JARs und Linux-SWT-Klassen im projektbezogenen Maven-Cache bereit. Milo wird aus Maven Central bezogen. Spoon vor der Installation vollständig schließen.

### Spoon unter Linux starten

Vom Workspace `ich-x20/` aus den lokalen Starter verwenden:

```sh
./work/start-pdi.sh
```

Der Starter wählt JDK 11, das lokale PDI-Benutzerprofil und standardmäßig das helle `Kali-Light`-GTK-Theme, damit Spoon-Beschriftungen lesbar sind. Ein bereits gesetztes `GTK_THEME` wird beibehalten.

Der Starter setzt `PENTAHO_METASTORE_FOLDER` auf `work/pdi-home/metastore`, damit PDI seine Sperrdatei im Projektarbeitsbereich anlegt. Beispieltransformationen bitte in `work/pdi-transformations` speichern.

Für den Start auf dieser Linux-Umgebung wurde das im PDI-ZIP enthaltene SWT-JAR unter `data-integration/libswt/linux/x86_64/` entpackt und der vom Launcher erwartete `../libswt`-Pfad als lokaler Symlink angelegt. Diese Anpassungen betreffen nur die Runtime unter `work/pdi-runtime` und werden nicht versioniert.

PDI 9.4 startet, kann aber das SWT-Browser-Widget nicht initialisieren: Die mitgelieferte SWT-Bibliothek sucht nach WebKitGTK 4.0 bzw. 1.0; Kali stellt WebKitGTK 4.1 und 6.0 bereit. Der Fehler betrifft eingebettete Browser-Inhalte und ist für die OPC-UA-Step-Entwicklung nicht erforderlich. Die GTK-Meldungen zu `GDK_NATIVE_WINDOWS` und einer negativen Trennlinienbreite sind kosmetische Laufzeitwarnungen.

## PDI-Regressionssuite mit Pan

Die gemeinsame Testsuite besteht aus versionierten KTR-Transformationen unter `src/test/resources/pdi/`. Der Build führt die JUnit-Unit-/Regressionstests auf Windows und Linux aus. Zusätzlich starten die plattformspezifischen Runner dieselben KTR-Fixtures headless über Pan. Der lokale OPC-UA-Simulator muss vom PDI-Prozess erreichbar sein und `NoSecurity` mit Browse-/Read-Zugriff anbieten.

Windows PowerShell aus `opc-ua-plugin/` (PDI muss nicht über Spoon geöffnet sein):

```powershell
$env:PDI_HOME = 'C:/Users/Andre/Programme/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
$env:OPCUA_TEST_ENDPOINT = 'opc.tcp://localhost:4841/wii/'
.\scripts\test-pan-regression.ps1
```

Linux aus `opc-ua-plugin/`:

```sh
export PDI_HOME='/pfad/zu/data-integration'
export PDI_JAVA_HOME='/pfad/zu/jdk-11'
export OPCUA_TEST_ENDPOINT='opc.tcp://localhost:4841/wii/'
./scripts/test-pan-regression.sh
```

Bei Podman unter Windows/WSL statt `localhost` die aktuelle WSL-IP verwenden. Die URL wird an beide KTR-Fixtures substituiert. Die Suite prüft Trigger mit Deadband `0` und `0.5`, gebündelte Benachrichtigungen bei fünf Sekunden, endliches Polling, unbegrenzte Trigger-Aufnahme bis zum äußeren Stop, Zeilenanzahl und `capture_id`-Gruppierung. Logs und CSV-Dateien landen unter `work/pdi-transformations/opcua-regression.*`.

Der zusätzliche Milo-Integrationstest läuft nur auf ausdrückliche Aktivierung mit `OPCUA_INTEGRATION_TEST=true`; er benötigt ebenfalls einen erreichbaren Simulator. Ohne diese Variable werden die JUnit-Unit-/Regressionstests ausgeführt und die zwei Milo-Live-Tests übersprungen (aktuell 37 Tests insgesamt).

Der separate Write-Step-Test nutzt einen sicheren Simulator mit Username/Passwort auf Port 4842. Die Servereinrichtung und temporäre Zugangsdaten stehen in [opc-ua-server/README.md](../../opc-ua-server/README.md). Danach aus `opc-ua-plugin/` starten:

```sh
export PDI_HOME='/pfad/zu/data-integration'
export PDI_JAVA_HOME='/pfad/zu/jdk-11'
export OPCUA_TEST_ENDPOINT='opc.tcp://127.0.0.1:4842/wii/'
export OPCUA_TEST_USERNAME='pdi-write-test'
read -rsp 'Simulator password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
./scripts/test-pan-write.sh
unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
```

Der Write-Runner prüft sowohl drei dynamische Eingangszeilen (`Int32`, `Boolean`, `String`) als auch den Einzelknotenmodus mit manuellem `Int32`-Wert. Beide Fälle schreiben und lesen die Werte zurück und prüfen den OPC-UA-Status `Good`. Das Passwort wird dafür nur im temporären Kettle-Home verwendet.

## OPC-UA-Testserver

Der Testserver nutzt die synthetische Datenquelle und benötigt weder Wii-Hardware noch PostgreSQL. Für den Containerbetrieb mit Podman unter Windows/WSL und die aktuelle Endpoint-Adresse siehe [Podman-Simulatoranleitung](../../docs/podman-opcua-simulator.md).

Für reproduzierbare Tests den im Sammelrepository versionierten Server unter `opc-ua-server/` verwenden. Damit laufen Plugin und Testserver mit demselben dokumentierten Stand. Aus dem Workspace-Verzeichnis:

```sh
cd pdi-plugin/opc-ua-server
uv sync
uv run wii-remote-adapter --config config.pdi-test.toml
```

- Endpoint: `opc.tcp://localhost:4841/wii/`
- Namespace-URI: `urn:raspberry:wii-remote-adapter`
- String-NodeIds: `Sequence`, `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt`, `Connected`
- Die synthetischen Werte werden 10-mal pro Sekunde aktualisiert.
- Mit `Ctrl+C` den Simulator beenden.

Der Server vergibt den Namespace-Index. Der Client soll beim Verbinden die Namespace-URI auflösen und `ns=2` nicht fest codieren.

### Verbindung prüfen

Der Simulator muss auf `localhost:4841` erreichbar sein, bevor die Transformation ausgeführt wird. Falls beim Start `address already in use` erscheint, belegt bereits ein Prozess den Port. Prüfe, ob das der Simulator ist; starte keinen zweiten, wenn er bereits läuft.

Der manuelle MVP-Lauf in Spoon war erfolgreich: `OPC UA Read` las die Node `Sequence` mit Status `Good`, und der JSON-Output-Step erzeugte eine Datei. Der aktuelle Wert ändert sich bei jedem Lauf.

Im Step-Dialog gibt es **Browse…** zum Durchsuchen der Knoten ab dem `Objects`-Ordner. Variablen zeigen beim Auswählen eine Live-Vorschau; **Knoten übernehmen** ergänzt die NodeId in der Konfiguration. **Preview** liest alle aktuell konfigurierten NodeIds einmal und zeigt eine Tabellen-Vorschau mit Wert, Status, Quellzeitstempel und Datentyp.

Die Browse- und Preview-Dialoge wurden für Java 11 kompiliert und ins Plugin-ZIP gepackt. Die neue ZIP-Version wurde lokal installiert und vom Nutzer in Spoon erfolgreich geprüft.

## Sichere OPC-UA-Verbindung testen

Der Simulator unterstützt anonyme Tests sowie Benutzername/Passwort mit modernen OPC-UA-Security-Policies. Standardmäßig bleibt die anonyme `NoSecurity`-Konfiguration aktiv. Für einen geschützten lokalen Test im Verzeichnis `opc-ua-server/` zuerst die Testkonfiguration kopieren und dann in `config.toml` den `[opcua]`-Block ändern:

```sh
cp config.pdi-test.toml config.toml
```

```toml
[opcua]
security_policies = ["Basic256Sha256_SignAndEncrypt"]
allow_anonymous = false
certificate_path = "opcua-certs/server.der"
private_key_path = "opcua-certs/server-key.pem"
```

Die Datei `config.toml` ist in `.gitignore` eingetragen. Der Pfad in der TOML wird relativ zu dieser Konfigurationsdatei aufgelöst. Vor dem Start des Simulators müssen im selben Terminal beide Zugangsdaten gesetzt sein; ihre Werte gehören weder in die TOML noch ins Git:

```sh
export OPCUA_TEST_USERNAME='opcua-test'
read -rsp 'Simulator password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
uv run wii-remote-adapter --config config.toml
```

Beim ersten Start erzeugt der Server `opc-ua-server/opcua-certs/server.der` und den privaten Schlüssel `server-key.pem`. Der private Schlüssel wird unter POSIX mit Dateirechten `0600` angelegt. Das Serverzertifikat wird lokal im Step-Dialog als **Trusted server certificate** ausgewählt. Den geschützten Simulator erst nach Beenden eines schon laufenden Servers auf Port 4841 starten. Zur anonymen Konfiguration zurückkehren: Server stoppen, beide Variablen im Terminal mit `unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD` löschen und `config.toml` löschen; danach `config.pdi-test.toml` verwenden.

Im Plugin-Dialog wähle dieselbe Policy (`Basic256Sha256`), den Modus `SignAndEncrypt`, Zertifikatsdatei und denselben Benutzernamen. Für einen lokalen Funktionstest kann das Passwort als **PDI Encrypted** eingetragen werden. Die XML enthält dann ein PDI-`Encrypted `-Feld; Pentaho bezeichnet dieses Verfahren als reversible Verschleierung, nicht als kryptografischen Schutz. Für einen produktiven Einsatz wähle **Environment variable** und trage zum Beispiel `${OPCUA_PASSWORD}` ein. PDI löst die Variable zur Laufzeit auf; der Wert soll über die Prozessumgebung bzw. das Laufzeit-Secret-Management bereitgestellt werden.

Die Eingabe ist maskiert. Derselbe Verbindungsdialog wird von Step, Browse und Preview verwendet. `None` darf nicht mit Benutzername/Passwort kombiniert werden. Für andere Testprofile kann der Server Policies aus `Basic256Sha256_Sign`, `Basic256Sha256_SignAndEncrypt`, `Aes128Sha256RsaOaep_Sign`, `Aes128Sha256RsaOaep_SignAndEncrypt`, `Aes256Sha256RsaPss_Sign` und `Aes256Sha256RsaPss_SignAndEncrypt` anbieten; im Plugin werden Policy und Modus separat ausgewählt. `Aes256Sha256RsaPss` nutzt den im Plugin gebündelten Bouncy-Castle-Provider.

Das Plugin vertraut nur dem ausgewählten Serverzertifikat. Es legt Clientzertifikat und privaten Client-Schlüssel lokal in `KETTLE_HOME/opcua-security/client-identity` sowie die Trustliste in `KETTLE_HOME/opcua-security/trust-list` ab. Diese privaten Dateien nicht ins Repository übernehmen.

Pentaho dokumentiert `Encr` als reversible Verschleierung: [PDI Encr.java](https://github.com/pentaho/pentaho-kettle/blob/master/core/src/main/java/org/pentaho/di/core/encryption/Encr.java). Die zweite Option hält deshalb den Passwortwert aus dem Transformations-XML heraus und erwartet die Variable zur Laufzeit.

## Polling im Transformation-Step

Im Register **Verbindung & Lesen** ist **Polling aktivieren** standardmäßig ausgeschaltet. Ist es aus, liest der Step jeden konfigurierten Knoten genau einmal; Polling-Intervall und -Anzahl werden ignoriert. So kann ein Job den Einzeldurchlauf steuern und selbst zwischen Ausführungen warten.

Ist Polling eingeschaltet, liest der Step alle konfigurierten Knoten in wiederholten Durchläufen. Das Intervall gilt zwischen diesen vollständigen Durchläufen. Eine positive **Polling count**-Zahl begrenzt die Anzahl; `0` bedeutet unbegrenzt, bis die Transformation gestoppt wird. Bei aktiviertem Polling muss das Intervall mindestens `1 ms` betragen. Es gibt keine Pause vor dem ersten oder nach dem letzten endlichen Durchlauf.

Eine unbegrenzte Ausführung hält die Transformation aktiv. Für Job-gesteuerte Wiederholungen Polling ausgeschaltet lassen und die Ausführungsfolge im Job planen.

Nach einer Änderung im OPC-UA-Step mit **OK** schließen. Spoon markiert die Transformation dann als geändert und fordert beim Speichern beziehungsweise Schließen zum Speichern auf. Die Änderung wird erst beim Speichern der `.ktr` dauerhaft übernommen; ein Lauf vor dem Speichern verwendet sonst den zuletzt gespeicherten Stand.

## Commit-Beschreibungen

Für lokale Commits einen prägnanten Titel und einen mehrzeiligen Beschreibungstext verwenden. Der Text sollte den Grund der Änderung, die wichtigsten Anpassungen und die tatsächliche Prüfung nennen. Keine nicht ausgeführten Tests als erfolgreich angeben. Der erste MVP-Commit `e674c44` enthält noch keinen Beschreibungstext; für neue Commits gilt diese ausführlichere Form.
