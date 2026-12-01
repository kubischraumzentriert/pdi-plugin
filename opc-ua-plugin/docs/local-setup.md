# Lokale Entwicklungsumgebung

## Installierte Komponenten

| Komponente | Lokaler Pfad |
|---|---|
| Pentaho PDI CE 9.4.0.0-343 | `../../../work/pdi-runtime/data-integration` |
| Temurin JDK 11.0.33.1 | `../../../work/tools/java11` |
| Apache Maven 3.10.2 | `../../../work/tools/maven` |
| PDI-Benutzerprofil | `../../../work/pdi-home` |
| Pentaho-Metastore | `../../../work/pdi-home/metastore` |
| Beispieltransformationen | `../../../work/pdi-transformations` |

Die Werkzeuge liegen im lokalen Workspace, nicht im Git-Repository und ändern weder das System-Java noch systemweite Pakete.

## Plugin bauen

Vom Repository-Verzeichnis aus:

```sh
./scripts/build.sh
```

Das Skript stellt zunächst die installierten PDI-9.4-JARs und SWT-Klassen in den projektbezogenen Maven-Cache `../../../work/m2`, dann baut es das Plugin-ZIP. Milo wird aus Maven Central bezogen. Die Pentaho `settings.xml` wird für diesen lokalen Build nicht benötigt.

ZIP installieren (Spoon vorher schließen):

```sh
./scripts/install-local.sh
```

Danach Spoon über `../../../work/start-pdi.sh` starten. Das Plugin erscheint als Transformation-Step **OPC UA Read**, sofern die PDI-Plugin-Registrierung es korrekt erkannt hat.

Für Downloads aus GitHub und Installation in eine andere vorhandene PDI-9.4-Installation siehe [docs/install-from-github.md](install-from-github.md). Build- und Installationsskripte unterstützen dafür `PDI_HOME` und `PDI_JAVA_HOME`.

## Spoon starten

Vom Arbeitsbereich aus den lokalen Starter verwenden:

```sh
../../../work/start-pdi.sh
```

Der Starter wählt JDK 11, das lokale PDI-Benutzerprofil und standardmäßig das helle `Kali-Light`-GTK-Theme, damit Spoon-Beschriftungen lesbar sind. Ein bereits gesetztes `GTK_THEME` wird beibehalten.

Der Starter setzt `PENTAHO_METASTORE_FOLDER` auf `../../../work/pdi-home/metastore`, damit PDI seine Sperrdatei im Projektarbeitsbereich anlegt. Beispiel-Transformationen bitte im Ordner `../../../work/pdi-transformations` speichern; `Downloads` liegt außerhalb des beschreibbaren Projektbereichs.

Für den Start auf dieser Linux-Umgebung wurde das im PDI-ZIP enthaltene SWT-JAR unter `data-integration/libswt/linux/x86_64/` entpackt und der vom Launcher erwartete `../libswt`-Pfad als lokaler Symlink angelegt. Diese Anpassungen betreffen nur die Runtime unter `work/pdi-runtime` und werden nicht versioniert.

PDI 9.4 startet, kann aber das SWT-Browser-Widget nicht initialisieren: Die mitgelieferte SWT-Bibliothek sucht nach WebKitGTK 4.0 bzw. 1.0; Kali stellt WebKitGTK 4.1 und 6.0 bereit. Der Fehler betrifft eingebettete Browser-Inhalte und ist für die OPC-UA-Step-Entwicklung nicht erforderlich. Die GTK-Meldungen zu `GDK_NATIVE_WINDOWS` und einer negativen Trennlinienbreite sind kosmetische Laufzeitwarnungen.

## OPC-UA-Testserver

Als lokaler Testserver dient eine lokale Kopie des eigenen Referenz-Repositories `kubischraumzentriert/opc_codesys_wiiremote`. Der Simulator läuft ohne Wii-Hardware und ohne PostgreSQL. Er bindet nur an localhost.

```sh
../../../work/start-opcua-simulator.sh
```

- Endpoint: `opc.tcp://127.0.0.1:4841/wii/`
- Namespace-URI: `urn:raspberry:wii-remote-adapter`
- String-NodeIds: `Sequence`, `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt`, `Connected`
- Die synthetischen Werte werden 10-mal pro Sekunde aktualisiert.
- Mit `Ctrl+C` den Simulator beenden.

Der Server vergibt den Namespace-Index. Der Client soll beim Verbinden die Namespace-URI auflösen und `ns=2` nicht fest codieren.

### Verbindung prüfen

Der Simulator muss auf `127.0.0.1:4841` erreichbar sein, bevor die Transformation ausgeführt wird. Falls beim Start `address already in use` erscheint, belegt bereits ein Prozess den Port. Prüfe, ob das der Simulator ist; starte keinen zweiten, wenn er bereits läuft.

Der manuelle MVP-Lauf in Spoon war erfolgreich: `OPC UA Read` las die Node `Sequence` mit Status `Good`, und der JSON-Output-Step erzeugte eine Datei. Der aktuelle Wert ändert sich bei jedem Lauf.

Im Step-Dialog gibt es **Browse…** zum Durchsuchen der Knoten ab dem `Objects`-Ordner. Variablen zeigen beim Auswählen eine Live-Vorschau; **Knoten übernehmen** ergänzt die NodeId in der Konfiguration. **Preview** liest alle aktuell konfigurierten NodeIds einmal und zeigt eine Tabellen-Vorschau mit Wert, Status, Quellzeitstempel und Datentyp.

Die Browse- und Preview-Dialoge wurden für Java 11 kompiliert und ins Plugin-ZIP gepackt. Die neue ZIP-Version wurde lokal installiert und vom Nutzer in Spoon erfolgreich geprüft.

## Sichere OPC-UA-Verbindung testen

Der Simulator unterstützt anonyme Tests sowie Benutzername/Passwort mit modernen OPC-UA-Security-Policies. Standardmäßig bleibt die bestehende anonyme `NoSecurity`-Konfiguration aktiv, damit bisherige Transformationen weiter funktionieren. Für den geschützten Test öffne `../../../work/opcua-wii-simulator.toml` und ändere den `[opcua]`-Block:

```toml
security_policies = ["Basic256Sha256_SignAndEncrypt"]
allow_anonymous = false
certificate_path = "opcua-certs/server.der"
private_key_path = "opcua-certs/server-key.pem"
```

Der Pfad in der TOML wird relativ zu dieser Konfigurationsdatei aufgelöst. Vor dem Start des Simulators müssen im selben Terminal beide Zugangsdaten gesetzt sein; ihre Werte gehören weder in die TOML noch ins Git:

```sh
export OPCUA_TEST_USERNAME='opcua-test'
read -rsp 'Simulator password: ' OPCUA_TEST_PASSWORD; export OPCUA_TEST_PASSWORD; echo
../../../work/start-opcua-simulator.sh
```

Beim ersten Start erzeugt der Server `../../../work/opcua-certs/server.der` und den privaten Schlüssel `server-key.pem`. Der private Schlüssel wird mit Dateirechten `0600` angelegt. Das Serverzertifikat wird lokal im Step-Dialog als **Trusted server certificate** ausgewählt. Den geschützten Simulator erst nach Beenden eines schon laufenden Servers auf Port 4841 starten. Zur anonymen Konfiguration zurückkehren: Server stoppen, beide Variablen im Terminal mit `unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD` löschen und `security_policies = ["NoSecurity"]`, `allow_anonymous = true` setzen.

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
