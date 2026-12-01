# Statusanker: PDI OPC UA Plugin

**Stand: 1. Dezember 2026**

Bei künftiger Arbeit an diesem Projekt wird dieser Statusanker nach relevanten Entscheidungen, Umgebungsänderungen und Implementierungsschritten fortgeschrieben.

## Ziel und Rahmen

Ein lokales Pentaho Data Integration OPC-UA-Plugin auf Basis von Eclipse Milo entwickeln und auf Windows sowie Linux betreiben. Erste Zielumgebung ist PDI CE 9.4.0.0-343 mit Java 11.

Das kanonische Repository ist das öffentliche GitHub-Sammelrepository `kubischraumzentriert/pdi-plugin`; Plugin und Testserver liegen in `opc-ua-plugin/` und `opc-ua-server/`. Dieses lokale Projekt arbeitet direkt mit dem Sammelrepository und dessen `origin`.

Accepted-Plattformstrategie gemäß ADR-001: eine Java-Codebasis und ein gemeinsames Plugin-ZIP, mit separaten Build-/Installationsskripten für Windows und Linux. Das ZIP wird in `PDI_HOME/plugins/pdi-opcua-plugin` entpackt; nach einem Spoon-Neustart ist der Step verfügbar. Der beidseitige Laufzeitsupport ist erst nach Build, Installation, Spoon-Dialog und einem begrenzten OPC-UA-Lauf je Plattform bestätigt.

Das eigene Repository `kubischraumzentriert/opc_codesys_wiiremote` dient als Referenz für den lokalen OPC-UA-Testserver. Sein Code wird nicht ins Plugin übernommen.

## Lokale Umgebung

- Windows: PDI CE 9.4.0.0-343 ist außerhalb des Repositories installiert. Spoon startet über die vorhandene `.bat`. Portables Temurin JDK 11.0.33.1 und Apache Maven 3.10.2 liegen unter `../work/tools`; Java 25 bleibt das System-Java. Der Windows-Build gegen die lokale PDI- und SWT-API ist am 1. Dezember 2026 erfolgreich. Podman 4.9.3 läuft in Ubuntu/WSL; der OPC-UA-Testcontainer ist gestartet. Windows erreicht den Server über die aktuelle WSL-IP, nicht über `127.0.0.1`; ein isolierter Windows-asyncua-Client las `Sequence`. Der Nutzer bestätigte am 1. Dezember sowohl den Zugriff aus Spoon als auch eine erfolgreiche Transformation: OPC-UA-Daten wurden empfangen und in eine JSON-Datei geschrieben.
- Linux: frühere lokale Entwicklung nutzte PDI unter `../work/pdi-runtime/data-integration`, Temurin JDK 11.0.33.1 und Maven 3.10.2 unter `../work/tools`. Diese Runtime-Dateien sind nicht versioniert.
- Für Skripte `PDI_HOME` auf `data-integration` und `PDI_JAVA_HOME` auf JDK 11 setzen. Betriebssystemspezifische Rechnerpfade bleiben außerhalb der dauerhaften Projektvorgaben.
- Der frühere Plugin-Unterordnerverlauf wurde in `opc-ua-plugin/` integriert. Der aktuelle Git-Root ist das Sammelrepository, nicht ein separates Plugin-Repository.

## OPC-UA-Testserver

- Lokale Referenzkopie: `../work/opc_codesys_wiiremote`.
- Isolierte Python-3.12.16-Umgebung mit `asyncua` 1.1.8; synthetische Daten, kein Wii-Controller und kein PostgreSQL.
- Konfiguration: `../work/opcua-wii-simulator.toml`; Starter: `../work/start-opcua-simulator.sh`.
- Endpoint: `opc.tcp://127.0.0.1:4841/wii/`; Namespace-URI: `urn:raspberry:wii-remote-adapter`.
- Relevante String-NodeIds: `Sequence`, `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt`, `Connected` sowie Session-/Button-Knoten.
- Frühere Python-Client-Verbindung war erfolgreich; Sequenz- und Beschleunigungswerte änderten sich. Der Namespace-Index wird dynamisch über die URI aufgelöst.

## Entwicklungsstand

- Entwicklungsgerüst ist als Maven-Projekt angelegt. Schritt-Metadaten verwenden PDI-Annotationen; enthalten sind ein einfacher SWT-Dialog, Laufzeit-Step, Datenklasse, SVG-Icon und Assembly für ein Plugin-ZIP.
- Erste Funktion: **OPC UA Read**, ein PDI-Transformation-Step, der per Polling ausgewählte String-NodeIds liest.
- Dialog-Konfiguration: Endpoint, Namespace-URI, kommaseparierte NodeIds, Polling-Intervall und Stichprobenzahl.
- Namespace-URI wird beim Verbindungsaufbau aufgelöst; kein fest codiertes `ns=2`.
- Ausgabe pro Node und Abfrage: `node_id`, `value`, `status`, `source_timestamp`. `value` ist in diesem MVP vorerst String.
- Milo **0.6.16** ist als Java-11-kompatible Linie eingebunden. Milo 1.x benötigt Java 17+, daher passt diese Linie zur installierten PDI-Runtime.
- Build erfolgreich mit `./scripts/build.sh`; Maven meldete `BUILD SUCCESS`. Maven übersprang Tests (`-DskipTests`); es wurden keine Tests hinzugefügt oder ausgeführt.
- Windows-Build mit `scripts/build.ps1`, PDI CE 9.4.0.0-343, Temurin 11.0.33.1 und Maven 3.10.2 ergab am 1. Dezember 2026 `BUILD SUCCESS`. Maven lud die öffentlichen Abhängigkeiten aus Maven Central; der Build übersprang Tests (`-DskipTests`). Das ZIP `target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip` wurde erzeugt und der Paketinhalt beginnt mit `pdi-opcua-plugin/`. Eine PowerShell-7-Inkompatibilität bei der stderr-Ausgabe von `java -version` wurde im Buildskript behoben. Build-Erfolg belegt noch keinen Plugin-Lauf in Spoon.
- Podman-Simulator: Image aus `opc-ua-server/Containerfile` mit asyncua 1.1.8 gebaut und Container `pdi-opcua-simulator` in Ubuntu/WSL gestartet; Port `4841/tcp` ist veröffentlicht. Ein Windows-asyncua-1.1.8-Client löste die Namespace-URI zu Index 2 auf und las `Sequence=1928`; der Containerclient las zuvor `Sequence=189`. Der Nutzer bestätigte den Zugriff aus Spoon über die WSL-IP. Anonyme Sessions dürfen laut gesetzter Rollenregel Browse/Read, aber nicht Write/Call. Die IP kann sich nach WSL-Neustarts ändern. Details stehen in `../docs/podman-opcua-simulator.md` und Proposed ADR-002.
- Windows-Ende-zu-Ende-Lauf: Der Nutzer führte die Transformation in Spoon aus. OPC-UA-Daten wurden empfangen und erfolgreich in eine JSON-Datei geschrieben. NodeIds, Statusfelder und die genaue Transformationskonfiguration wurden in dieser Rückmeldung nicht spezifiziert.
- Paket: `target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip` (ca. 18 MB, einschließlich Milo-Laufzeitabhängigkeiten).
- Paket wurde mit `./scripts/install-local.sh` nach `../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert.
- Der erste Dialog-Aufruf meldete `Unable to find class loader for plugin: OpcUaRead/OPC UA Read`. Die separate Klassenlader-Gruppe wurde entfernt und `getDialog(Shell, StepMetaInterface, TransMeta, String)` nach SDK-Muster ergänzt. Anschließend ließen sich Step und Transformation öffnen.
- Nutzer konnte den ersten Transformation-Entwurf nicht unter `~/Downloads` speichern. Das liegt außerhalb des beschreibbaren Projektarbeitsbereichs; den KTR-Test bitte unter `../work/pdi-transformations/` speichern.
- Nutzer hat Spoon zum Beheben der Start-/Metastore-Frage geschlossen. Der Starter ist so angepasst, dass `PENTAHO_METASTORE_FOLDER` auf `../work/pdi-home/metastore` zeigt und `../work/pdi-transformations` angelegt wird. Ein Startversuch aus der Codex-Tool-Umgebung scheiterte an `gtk_init_check()` (keine nutzbare GTK-Desktop-Anzeige dort); Spoon bitte im Desktop-Terminal mit `../work/start-pdi.sh` starten.
- Der erste Transformation-Lauf scheiterte an einer SLF4J-Classloader-Kollision: Plugin-`KettleURLClassLoader` lud `slf4j-api`, aber `StaticLoggerBinder` kam aus dem PDI-Parent-Loader. POM und Assembly-Descriptor schließen `org.slf4j:slf4j-api` aus dem Paket aus. Danach wurde das Plugin neu gebaut und installiert; die Plugin-Libs enthalten kein eigenes `slf4j-api` mehr.
- Nutzer konnte `Transformation 1.ktr` speichern, den Output-Step ergänzen und die Transformation erfolgreich ausführen. Der JSON-Output enthielt `node_id: Sequence`, `value: 37151`, `Good`-Status und Quellzeitstempel. Damit ist der erste Ende-zu-Ende-Leselauf des OPC-UA-MVPs bestätigt.
- Der Simulator ließ sich aus der Codex-Ausführungsumgebung nicht zusätzlich starten; beim Nutzer meldete Port 4841 `address already in use`, was mit dem bereits laufenden Server vereinbar ist. Kein weiterer Simulator-Prozess ist nötig, wenn der Testserver bereits läuft.
- Step-Dialog hat jetzt **Browse…** und **Preview**. Browse lädt den Adressraum ab `Objects` und zeigt bei Variablenauswahl einen Livewert; NodeIds werden mit Namespace-URI gespeichert, damit wechselnde Namespace-Indizes unterstützt sind. Preview liest die eingetragene Node-Liste und zeigt Wert, Status, Quellzeitstempel und Datentyp.
- Browser und Vorschau kompilieren im Java-11-Build; Klassen sind im Plugin-JAR enthalten. Das aktualisierte ZIP wurde nach dem Schließen von Spoon in `../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert. Die installierte Version enthält kein eigenes `slf4j-api`. Nutzer hat bestätigt, dass Browse und Preview in Spoon funktionieren.
- Neue Sicherheitsfunktionen sind im Arbeitsbaum umgesetzt: Plugin-Dialog bietet `None`, `Basic256Sha256`, `Aes128_Sha256_RsaOaep`, `Aes256_Sha256_RsaPss`, Modus `Sign`/`SignAndEncrypt`, Username, maskiertes Passwort, Serverzertifikat und Passwortspeicher.
- Die Verbindung prüft bei sicheren Endpunkten das explizit gewählte Serverzertifikat. Ein Clientzertifikat samt privatem Schlüssel und Trustliste wird lokal unter `KETTLE_HOME/opcua-security` verwaltet. Browse und Preview verwenden dieselben Verbindungsdaten wie der Read-Step.
- Passwortoptionen: PDI-`Encrypted` oder Umgebungsvariablen-Referenz wie `${OPCUA_PASSWORD}`. Zur Laufzeit werden PDI-Variablen substituiert. Hash-only ist für OPC-UA-Login ungeeignet, da der Client das verwendbare Passwort an den sicheren OPC-UA-Tokenprozess übergeben muss. PDI-`Encrypted` ist laut Pentaho reversible Verschleierung und kein kryptografischer Schutz.
- Lokale Simulator-Kopie erweitert: Security Policies einstellbar; anonymer Zugriff konfigurierbar; Testbenutzer kommt ausschließlich aus `OPCUA_TEST_USERNAME` / `OPCUA_TEST_PASSWORD`; Authentifizierung wird nicht mit `NoSecurity` angeboten; Serverzertifikat und privater Schlüssel werden persistiert. `../work/opcua-wii-simulator.toml` bleibt standardmäßig anonym mit `NoSecurity`, um vorhandene Tests nicht umzustellen.
- `./scripts/build.sh` ergab `BUILD SUCCESS` für das Plugin-ZIP; Maven übersprang Tests. Python-Syntaxprüfung (`compileall`) sowie Abgleich der Konfigurations- und Security-APIs gegen lokal vorhandene asyncua-1.1.8-Definitionen waren erfolgreich. `git diff --check` ist sauber. Der sichere End-to-End-Lauf in Spoon steht noch aus.
- Das neue ZIP wurde mit `./scripts/install-local.sh` in `../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert. PDI beim nächsten Test vollständig neu starten, damit die Änderungen geladen werden.
- Der Python-Testserver wurde zusätzlich als eigenständiges, auf den OPC-UA-Testbetrieb zugeschnittenes Unterprojekt nach `opc-ua-server/` ins GitHub-Sammelrepo aufgenommen. Enthalten sind der synthetische Daten-Generator, Servercode, Beispielkonfiguration, Tests und die Anleitung für `OPCUA_TEST_USERNAME` / `OPCUA_TEST_PASSWORD`. Virtuelle Python-Umgebungen und generierte private Zertifikate wurden ausgeschlossen; `opcua-certs/` ist ignoriert.
- Step-Dialog neu gegliedert: **Verbindung & Lesen** sowie **Sicherheit**. Polling-Checkbox ist standardmäßig aus; aus bedeutet ein Durchlauf. Bei aktiviertem Polling ist `poll count = 0` unbegrenzt, ein positiver Wert die Zahl vollständiger Durchläufe. Intervall wird nur zwischen Durchläufen verwendet und muss dann mindestens 1 ms betragen. Fehlt `pollingEnabled` im XML, ist Polling aus; ältere Pollcount-Werte werden nicht als Ersatz verwendet.
- Ursache des ignorierten Polling-Hakens gefunden: PDI serialisiert Booleans im KTR-XML als `Y`/`N`; `Boolean.parseBoolean("Y")` ergibt `false`. XML-Loader parst `Y`, `N`, `true`, `false` und `1` nun korrekt. Dieselbe Korrektur gilt für die Passwortspeicher-Option.
- Nutzer meldete weiterhin ignorierte Pollcount-Eingaben. Laufzeit liest Polling-Flag, Anzahl und Intervall jetzt einmal in `init()` ein und gibt die effektive Konfiguration sowie den Abschlusszähler im Spoon-Log aus. Dadurch ist der tatsächlich ankommende Step-Zustand sichtbar. Änderung wurde für Java 11 gebaut und lokal installiert; Tests wurden übersprungen.
- Spoon neu starten und im Transformationslog nach `OPC UA polling config loaded: enabled=..., configured count=..., configured interval=..., effective passes=...` sowie `OPC UA read completed after ... poll cycle(s)` sehen. Ein manueller Lauf mit Count 0 und 100 steht noch aus.
- Nutzer bestätigte, dass Polling nach dem Speichern der Transformation funktioniert. `OpcUaReadDialog.save()` markiert `OpcUaReadMeta` nach tatsächlichen Feldänderungen explizit mit `setChanged()`. Nutzer bestätigte anschließend, dass Spoon nun wie bei anderen Steps den geänderten Zustand bzw. Speichern-Hinweis anzeigt. Java-11-Build erfolgreich, lokal installiert und vom Nutzer in Spoon bestätigt.
- Neue Anleitung `docs/install-from-github.md` erklärt Quellcode-Download, Build und Integration in vorhandene PDI 9.4-Installationen. Build- und Installationsskripte akzeptieren nun `PDI_HOME`, `PDI_JAVA_HOME`, `MAVEN_BIN` und optional `PDI_MAVEN_REPO`.
- Anleitung für den sicheren Simulatorstart, Umgebungsvariablen, Zertifikatspfad und beide Passwortoptionen in `docs/local-setup.md` ergänzt; README und Fahrplan aktualisiert.

## Offene Punkte und nächste Schritte

1. XML-Speicherung der gebrowsten NodeId-Angaben beim Wiederöffnen einer `.ktr`-Transformation prüfen.
2. Simulator auf `Basic256Sha256_SignAndEncrypt` mit Testaccount konfigurieren und sichere Verbindung, ungültige Zugangsdaten, Zertifikatsfehler sowie `${OPCUA_PASSWORD}` manuell prüfen.
3. Fehler- und Stop-Verhalten für Verbindungsabbrüche und Polling sauber behandeln.
4. Danach typisierte PDI-Ausgabe, Subscriptions und Schreiben priorisieren.
5. Den Linux-Build und einen begrenzten OPC-UA-Transformationslauf nach den Plattformskript-Änderungen erneut nachvollziehen. Branch- und PR-Ablauf siehe `../docs/development/WORKFLOW.md`.

## Commit-Pflege

Künftige lokale Commits bekommen eine Beschreibung zusätzlich zum Titel. Sie fasst Motivation, wichtige Änderungen und die tatsächlich ausgeführte Prüfung zusammen. Der erste MVP-Commit `e674c44` hat noch keinen Beschreibungstext; der Commit selbst bleibt unverändert.

## Referenzen

- Pentaho PDI Developer Guide: [Writing your own Pentaho Data Integration Plug-In](https://pentaho-public.atlassian.net/wiki/spaces/EAI/pages/364315125/Writing%2Byour%2Bown%2BPentaho%2BData%2BIntegration%2BPlug-In).
- PDI-Beispiele: `pentaho/pdi-sdk-plugins`; aktuelle Samples dienen der Plugin-Struktur, die installierte PDI-9.4-API ist maßgeblich.
- Eclipse Milo: `org.eclipse.milo:sdk-client:0.6.16`.
