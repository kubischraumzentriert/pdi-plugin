# Statusanker: PDI OPC UA Plugin

**Stand: 1. Dezember 2026**

Bei künftiger Arbeit an diesem Projekt wird dieser Statusanker nach relevanten Entscheidungen, Umgebungsänderungen und Implementierungsschritten fortgeschrieben.

## Ziel und Rahmen

Ein lokales Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo entwickeln. PDI CE 9.4.0.0-343 und Java 11 bilden die erste Zielumgebung. Das Git-Repository bleibt vorerst lokal; ein Remote wird erst nach einem belastbaren Zwischenstand ergänzt.

Das eigene Repository `kubischraumzentriert/opc_codesys_wiiremote` dient als lokaler OPC-UA-Testserver. Es ist eine Anregung und Testumgebung; sein Code wird nicht ins Plugin übernommen.

## Lokale Umgebung

- Kanonische lokale Arbeitskopie: `../../pdi-plugin`, Branch `main`, mit regulärem `origin` für Fetch und Push. Darin liegt das Plugin unter `opc-ua-plugin/` und der Simulator unter `opc-ua-server/`; beide können gemeinsam im Sammelrepository bearbeitet werden.
- Aktuelle Feature-Arbeitskopie: `../../pdi-plugin`, Branch `feature/opcua-trigger-subscription`, erstellt von sauberem `main`-Stand `9d3097c`. Branch ist auch auf dem GitHub-Remote angelegt. Featureänderungen bleiben zunächst hier; noch nicht committed oder gepusht.
- Das bisherige separate Plugin-Repository `../../pdi-opcua-plugin` bleibt als Sicherung erhalten. Sein Remote `github-aggregate` ist nur zum Fetchen konfiguriert; die Push-URL ist deaktiviert, damit kein Plugin-Commit versehentlich das Sammelrepo-Wurzelverzeichnis überschreibt.
- Die neu geklonte Arbeitskopie wurde auf GitHub `main` geholt. Ihr `opc-ua-plugin/`-Tree stimmte vor den lokalen Anpassungen mit dem Tree des separaten Plugin-Backups überein.
- Die Build- und Installationsskripte erkennen die Arbeitskopie in `pdi-plugin/opc-ua-plugin` und lösen die gemeinsame `work/`-Runtime eine Verzeichnisebene höher auf. Build aus dem Sammel-Klon war erfolgreich; das Plugin wurde in die PDI-Runtime installiert. Die installierte und gebaute Plugin-JAR haben dieselbe SHA-256-Prüfsumme. Spoon muss nach der Installation neu gestartet werden.
- MVP-Basiscommit: `e674c44` (`Implement OPC UA Read MVP`); er hat nur einen Titel. Der nachfolgende Browse-/Preview-Commit enthält Titel und ausführliche Beschreibung. Für weitere Commits gilt dasselbe Format: Motivation, wesentliche Änderungen und tatsächliches Prüfergebnis.
- PDI CE **9.4.0.0-343**: `../../work/pdi-runtime/data-integration`.
- Temurin **JDK 11.0.33.1** und Apache Maven **3.10.2**: `../../work/tools`; System-Java 25 bleibt unverändert.
- Projektbezogener Maven-Cache: `../../work/m2`.
- Build-Skript erstellt ein Compile-JAR für die entpackten SWT-Klassen aus der lokalen PDI-Installation und installiert PDI-JARs in den Maven-Cache. Pentaho `settings.xml` ist für diesen lokalen Build nicht erforderlich.
- Spoon-Starter: `../../work/start-pdi.sh`; setzt JDK 11, `KETTLE_HOME=../../work/pdi-home` und standardmäßig `GTK_THEME=Kali-Light`.
- Spoon-Starter setzt jetzt außerdem `PENTAHO_METASTORE_FOLDER=../../work/pdi-home/metastore` und erstellt `../../work/pdi-transformations` als Speicherort für Test-KTRs. Dadurch bleibt die Metastore-Sperrdatei im Projektarbeitsbereich.
- PDI-SWT-Nativbibliotheken wurden aus dem mitgelieferten SWT-JAR entpackt; die Launcher-Pfade unter `work/pdi-runtime` sind angepasst. Diese Runtime-Dateien sind nicht Teil des Git-Repositories.
- Bekannte Startmeldungen: eingebettetes WebKitGTK wird nicht gefunden (für den OPC-UA-Step nicht erforderlich), dazu GTK-Warnungen zu `GDK_NATIVE_WINDOWS` und Separator-Breite. Spoon startet trotzdem.

## OPC-UA-Testserver

- Lokale Referenzkopie: `../../work/opc_codesys_wiiremote`.
- Isolierte Python-3.12.16-Umgebung mit `asyncua` 1.1.8; synthetische Daten, kein Wii-Controller und kein PostgreSQL.
- Konfiguration: `../../work/opcua-wii-simulator.toml`; Starter: `../../work/start-opcua-simulator.sh`.
- Endpoint: `opc.tcp://127.0.0.1:4841/wii/`; Namespace-URI: `urn:raspberry:wii-remote-adapter`.
- Beim aktuellen lokalen Check war der Simulator auf Port 4841 bereits aktiv. Ein OPC-UA-Client verband sich erfolgreich und las `Sequence` (Beispielwert `155869`); keinen zusätzlichen Prozess starten, solange dieser Server erreichbar ist.
- Relevante String-NodeIds: `Sequence`, `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt`, `Connected` sowie Session-/Button-Knoten.
- Frühere Python-Client-Verbindung war erfolgreich; Sequenz- und Beschleunigungswerte änderten sich. Der Namespace-Index wird dynamisch über die URI aufgelöst.

## Entwicklungsstand

- Release-Kandidat `v0.1.0`: finales ZIP `target/pdi-opcua-plugin-0.1.0.zip`, SHA-256 `db35c926a25167299396e874968a5e37438e894f4cbf89ee681e32977f61d090. Neu gebaut mit Java 11; 6 Unit-/Regressionstests bestanden, 2 opt-in Integrationstests im Standard-Build übersprungen; beide Integrationstests separat gegen den Simulator bestanden. Das finale Paket wurde lokal installiert und alle fünf Pan-Szenarien bestanden.

- Release-Paket 0.1.0 vorbereitet: `pom.xml` nutzt jetzt Version `0.1.0`, das Paket heißt `pdi-opcua-plugin-0.1.0.zip`, und `install-local.sh` leitet den ZIP-Namen dynamisch aus der Maven-Version ab. README und Download-Anleitung enthalten den Release-Installationsweg; `CHANGELOG.md` fasst Umfang und geprüfte Plattform zusammen.
- Release-ZIP SHA-256: `db35c926a25167299396e874968a5e37438e894f4cbf89ee681e32977f61d090`. Java-11-Build erfolgreich (6 Unit-/Regressionstests; 2 opt-in Integrationstests im Standard-Build übersprungen). Beide Integrationstests danach gegen Simulator bestanden; die fünf Pan-Szenarien mit dem installierten 0.1.0-Paket bestanden.
- Geprüfte Plattform für 0.1.0: Linux, PDI CE 9.4.0.0-343, Java 11. Die Plugin-ZIP selbst enthält keine SWT/PDI-Laufzeit; Windows Build-Skripte und Windows-Spoon wurden noch nicht geprüft.
- Rückfrage des Nutzers, ob nach der Installation wirklich die aktuelle Plugin-JAR geladen wird: `../../work/start-pdi.sh` zeigt auf genau `../../work/pdi-runtime/data-integration`; dort stimmt die installierte JAR mit dem zuletzt gebauten Artefakt überein (SHA-256 `470d3a2ec3213559bbe5ad87939bbe822d341ac2608887cbf75b3e5b84ab07ed`). Pan hatte mit der Logikversion unmittelbar davor im 5-Sekunden-Test mehrere gebündelte, aber unterschiedliche `Sequence`-Benachrichtigungen (`253982`, `253983`, `253984`) mit je eigener `capture_id` ausgegeben.
- 18 Ausgabezeilen bei zwei ausgewählten Datenknoten entsprechen neun Trigger-Aufnahmen. Mehrere Notifications können im Publishing-Zyklus gemeinsam vom Server eintreffen; die Anzahl der Zeilen alleine weist nicht auf einen veralteten Step hin. Bei der Spoon-Prüfung deshalb `Sequence`-Werte über `capture_id` vergleichen. Spoon muss nach Plugin-Installation neu gestartet werden, um eine neue JAR zu laden.
- Step-Hilfetext und Dokumentation erklären jetzt, dass das Subscription-Intervall den angeforderten Zustell-/Publishing-Zyklus setzt und der Server darin mehrere gepufferte Änderungen gemeinsam zustellen kann. Die Dokumentation verweist auf OPC UA Part 4, Abschnitt 5.13.1 und Abschnitt 7.22.2.
- Nutzer meldete: Deadband `1` unterdrückt Sequenzänderungen; Deadband `0` erzeugt nach einem 5-Sekunden-Intervall wiederholt denselben Sequenzwert. OPC-UA-`AbsoluteDeadband` löst erst aus, wenn `abs(letzter Wert - aktueller Wert) > Deadband`; genau `+1` oder `-1` ist bei Wert `1` also korrekt unterdrückt.
- Ursache der Duplikate: Nach jeder gepufferten Subscription-Benachrichtigung las der Step den Trigger-Knoten synchron erneut. Mehrere ältere Benachrichtigungen konnten dadurch denselben neueren aktuellen Triggerwert ausgeben. Die Trigger-Zeile verwendet jetzt den `DataValue` der konkreten Benachrichtigung; die übrigen ausgewählten Knoten werden weiterhin als gemeinsamer aktueller Snapshot gelesen.
- Regression erweitert: `TriggerSnapshotTest` prüft, dass der Benachrichtigungswert den späteren aktuellen Read ersetzt. Die Pan-Suite enthält jetzt zusätzlich ein 5-Sekunden-Intervall und bestätigt drei unterschiedliche `Sequence`-Werte über drei `capture_id`s.
- Java-11-Build: `BUILD SUCCESS`, 6 Unit-/Regressionstests bestanden, 2 Live-Integrationstests standardmäßig übersprungen. Danach liefen beide Opt-in-Integrationstests mit dem aktiven Simulator erfolgreich (auch mit 5-Sekunden-Subscriptionintervall). Pan-Suite mit fünf Szenarien erfolgreich, einschließlich `trigger-batched-5s`; alle drei Sequenzwerte waren verschieden. Plugin-JAR wurde lokal installiert; Build- und installierte JAR stimmen mit SHA-256 `b5edfc55c5965a8e844fc2bb292142cf33f7294f98a2f620d189121519b6d5a1` überein.
- Trigger-/Subscription-Feature wird auf `feature/opcua-trigger-subscription` entwickelt. Der **Trigger & Subscription**-Reiter hält Trigger-NodeId, absolutes Deadband und Publishing-Intervall getrennt von Verbindung, Node-Auswahl und Sicherheitsangaben.
- Trigger- und Polling-Modus sind exklusiv. `poll count` heißt abhängig vom Modus **Polling count** oder **Trigger capture count**; positive Zahlen zählen vollständige Durchläufe/Aufnahmen, `0` bedeutet unbegrenzt. Triggerintervall ist die angeforderte OPC-UA-Publishing-Frequenz.
- `OpcUaTriggerReader` kapselt Milo Subscription und Batch-Snapshot-Read. Er verwirft den ersten Wert als Subscription-Baseline. Eine spätere Änderung des Trigger-Knotens liest alle ausgewählten Datenknoten gebündelt; alle resultierenden Zeilen teilen `capture_id`.
- Deadband `0` verwendet keinen Filter und erhält damit alle Wertänderungen auch für nichtnumerische Trigger. Ein positiver Wert setzt den OPC-UA-`AbsoluteDeadband`-Filter; dieser ist nur für numerische Knoten geeignet. Prozent-Deadband ist noch nicht implementiert.
- Trigger-Ereignisse werden mit Queuegröße 1024 gepuffert. Bei Überlastung werden ältere Ereignisse verworfen und die Zahl im Step-Log gemeldet. Die Subscription wird beim Dispose vor dem Client geschlossen.
- `OpcUaConnection` und die Security-/Zertifikatslogik wurden für diese Funktion nicht geändert. Endpoint-Auflösung, Policy-/Mode-Auswahl, Benutzeranmeldung, Zertifikatvalidierung und die persistente Clientidentität verwenden denselben Codepfad wie der bestehende Polling-Step.
- Unit-/Regressionstests: `TriggerEventBufferTest` prüft Baseline, spätere Events und Drop-oldest bei Überlauf; `TriggerSnapshotTest` bewahrt den Wert einer konkreten Trigger-Benachrichtigung; `PdiXmlBooleanTest` bewahrt `Y/N`, `true/false`, `1` und Null-Kompatibilität. `scripts/build.sh` führt diese Tests jetzt mit aus.
- Der Opt-in-Milo-Integrationstest `OpcUaTriggerReaderIntegrationTest` wurde mit `OPCUA_INTEGRATION_TEST=true` gegen den erreichbaren Simulator auf `opc.tcp://127.0.0.1:4841/wii/` ausgeführt. Er prüft mehrere vollständige Snapshot-Reads, keine Baseline-Aufnahme, Deadband `0` und positives absolutes Deadband; beide Fälle erfolgreich.
- Zwei ausführbare PDI-KTR-Fixtures liegen unter `src/test/resources/pdi/`. `scripts/test-pan-regression.sh` hat mit `pan.sh` zunächst vier PDI-Szenarien erfolgreich geprüft; die neuere Ausführung ergänzt `trigger-batched-5s`, das bei drei Aufnahmen drei verschiedene `Sequence`-Werte bestätigt. Für endliche Ausführungen stimmen Count und die Zuordnung von `Sequence`/`AccelX` zu je einer gemeinsamen `capture_id`; Count `0` blieb aktiv, bis die Suite Pan stoppte.
- `./scripts/build.sh` ergab zunächst `BUILD SUCCESS`, inklusive Plugin-ZIP. Der aktuelle Java-11-Build führte 6 Unit-/Regressionstests erfolgreich aus und übersprang die zwei Opt-in-Integrationstests ohne gesetzte Umgebungsvariable.
- Plugin wurde nach Bestätigung, dass Spoon geschlossen ist, in `work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert. Installierte Plugin-JAR und Build-JAR haben dieselbe SHA-256-Prüfsumme `6fa5fa814e14b73b05a9e58fd389b598e9eb6f77a4bb999bad09c10007074e33`.
- Der Trigger-Step wurde headless mit `pan` Ende-zu-Ende ausgeführt; drei Trigger-Aufnahmen ergaben sechs Zeilen für zwei Datenknoten und endeten mit Erfolg. Spoon-UI-Prüfung des neuen Registers, Speichern/Wiederöffnen und JSON-Output bleibt offen. Der Secure-Mode-Lauf gegen den Simulator bleibt ebenfalls ein manueller Regressionstest.

- Nutzer meldete nach dem Spoon-Start, dass das Step-Namensfeld fehlt. `OpcUaReadDialog` hatte Endpoint- und Leseoptionen, aber kein sichtbares Feld für den Namen. Das Feld **Step name** ist ergänzt; beim Bestätigen gibt der Dialog den Namen an Spoon zurück. Java-11-Build erfolgreich. Nach dem Schließen von Spoon wurde das Plugin aus dem kanonischen Klon in die `start-pdi.sh`-Runtime installiert; gebaute und installierte Plugin-JAR haben dieselbe SHA-256-Prüfsumme. Nutzer bestätigte nach Installation und Neustart, dass das Step-Namensfeld sichtbar ist.

- Entwicklungsgerüst ist als Maven-Projekt angelegt. Schritt-Metadaten verwenden PDI-Annotationen; enthalten sind ein einfacher SWT-Dialog, Laufzeit-Step, Datenklasse, SVG-Icon und Assembly für ein Plugin-ZIP.
- Erste Funktion: **OPC UA Read**, ein PDI-Transformation-Step, der per Polling ausgewählte String-NodeIds liest.
- Dialog-Konfiguration: Endpoint, Namespace-URI, kommaseparierte NodeIds, Polling-Intervall und Stichprobenzahl.
- Namespace-URI wird beim Verbindungsaufbau aufgelöst; kein fest codiertes `ns=2`.
- Ausgabe pro Node und Abfrage: `node_id`, `value`, `status`, `source_timestamp`. `value` ist in diesem MVP vorerst String.
- Milo **0.6.16** ist als Java-11-kompatible Linie eingebunden. Milo 1.x benötigt Java 17+, daher passt diese Linie zur installierten PDI-Runtime.
- Build erfolgreich mit `./scripts/build.sh`; Maven meldete `BUILD SUCCESS`. Maven übersprang Tests (`-DskipTests`); es wurden keine Tests hinzugefügt oder ausgeführt.
- Paket: `target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip` (ca. 18 MB, einschließlich Milo-Laufzeitabhängigkeiten).
- Paket wurde mit `./scripts/install-local.sh` nach `../../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert.
- Der erste Dialog-Aufruf meldete `Unable to find class loader for plugin: OpcUaRead/OPC UA Read`. Die separate Klassenlader-Gruppe wurde entfernt und `getDialog(Shell, StepMetaInterface, TransMeta, String)` nach SDK-Muster ergänzt. Anschließend ließen sich Step und Transformation öffnen.
- Nutzer konnte den ersten Transformation-Entwurf nicht unter `~/Downloads` speichern. Das liegt außerhalb des beschreibbaren Projektarbeitsbereichs; den KTR-Test bitte unter `../../work/pdi-transformations/` speichern.
- Nutzer hat Spoon zum Beheben der Start-/Metastore-Frage geschlossen. Der Starter ist so angepasst, dass `PENTAHO_METASTORE_FOLDER` auf `../../work/pdi-home/metastore` zeigt und `../../work/pdi-transformations` angelegt wird. Ein Startversuch aus der Codex-Tool-Umgebung scheiterte an `gtk_init_check()` (keine nutzbare GTK-Desktop-Anzeige dort); Spoon bitte im Desktop-Terminal mit `../../work/start-pdi.sh` starten.
- Der erste Transformation-Lauf scheiterte an einer SLF4J-Classloader-Kollision: Plugin-`KettleURLClassLoader` lud `slf4j-api`, aber `StaticLoggerBinder` kam aus dem PDI-Parent-Loader. POM und Assembly-Descriptor schließen `org.slf4j:slf4j-api` aus dem Paket aus. Danach wurde das Plugin neu gebaut und installiert; die Plugin-Libs enthalten kein eigenes `slf4j-api` mehr.
- Nutzer konnte `Transformation 1.ktr` speichern, den Output-Step ergänzen und die Transformation erfolgreich ausführen. Der JSON-Output enthielt `node_id: Sequence`, `value: 37151`, `Good`-Status und Quellzeitstempel. Damit ist der erste Ende-zu-Ende-Leselauf des OPC-UA-MVPs bestätigt.
- Der Simulator ließ sich aus der Codex-Ausführungsumgebung nicht zusätzlich starten; beim Nutzer meldete Port 4841 `address already in use`, was mit dem bereits laufenden Server vereinbar ist. Kein weiterer Simulator-Prozess ist nötig, wenn der Testserver bereits läuft.
- Step-Dialog hat jetzt **Browse…** und **Preview**. Browse lädt den Adressraum ab `Objects` und zeigt bei Variablenauswahl einen Livewert; NodeIds werden mit Namespace-URI gespeichert, damit wechselnde Namespace-Indizes unterstützt sind. Preview liest die eingetragene Node-Liste und zeigt Wert, Status, Quellzeitstempel und Datentyp.
- Browser und Vorschau kompilieren im Java-11-Build; Klassen sind im Plugin-JAR enthalten. Das aktualisierte ZIP wurde nach dem Schließen von Spoon in `../../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert. Die installierte Version enthält kein eigenes `slf4j-api`. Nutzer hat bestätigt, dass Browse und Preview in Spoon funktionieren.
- Neue Sicherheitsfunktionen sind im Arbeitsbaum umgesetzt: Plugin-Dialog bietet `None`, `Basic256Sha256`, `Aes128_Sha256_RsaOaep`, `Aes256_Sha256_RsaPss`, Modus `Sign`/`SignAndEncrypt`, Username, maskiertes Passwort, Serverzertifikat und Passwortspeicher.
- Die Verbindung prüft bei sicheren Endpunkten das explizit gewählte Serverzertifikat. Ein Clientzertifikat samt privatem Schlüssel und Trustliste wird lokal unter `KETTLE_HOME/opcua-security` verwaltet. Browse und Preview verwenden dieselben Verbindungsdaten wie der Read-Step.
- Passwortoptionen: PDI-`Encrypted` oder Umgebungsvariablen-Referenz wie `${OPCUA_PASSWORD}`. Zur Laufzeit werden PDI-Variablen substituiert. Hash-only ist für OPC-UA-Login ungeeignet, da der Client das verwendbare Passwort an den sicheren OPC-UA-Tokenprozess übergeben muss. PDI-`Encrypted` ist laut Pentaho reversible Verschleierung und kein kryptografischer Schutz.
- Lokale Simulator-Kopie erweitert: Security Policies einstellbar; anonymer Zugriff konfigurierbar; Testbenutzer kommt ausschließlich aus `OPCUA_TEST_USERNAME` / `OPCUA_TEST_PASSWORD`; Authentifizierung wird nicht mit `NoSecurity` angeboten; Serverzertifikat und privater Schlüssel werden persistiert. `../../work/opcua-wii-simulator.toml` bleibt standardmäßig anonym mit `NoSecurity`, um vorhandene Tests nicht umzustellen.
- Der synthetische OPC-UA-Generator liegt in `opc-ua-server/src/wii_adapter/sources.py` (`SimulatorSource`). Im Sammelrepository sind kein Podman-/Containerfile und kein OPC-UA-Container definiert. Die lokale Podman-Speicher-Metadatenprüfung zeigte nur `tr_pg`; keinen OPC-UA-Generatorcontainer. Die Podman-CLI selbst ließ sich in der Codex-Umgebung wegen des schreibgeschützten `/run/user/1000/libpod` nicht ausführen. Polling ist Clientverhalten und erfordert keine Änderung am Generator.
- `./scripts/build.sh` ergab `BUILD SUCCESS` für das Plugin-ZIP; Maven übersprang Tests. Python-Syntaxprüfung (`compileall`) sowie Abgleich der Konfigurations- und Security-APIs gegen lokal vorhandene asyncua-1.1.8-Definitionen waren erfolgreich. `git diff --check` ist sauber. Der sichere End-to-End-Lauf in Spoon steht noch aus.
- Das neue ZIP wurde mit `./scripts/install-local.sh` in `../../work/pdi-runtime/data-integration/plugins/pdi-opcua-plugin` installiert. PDI beim nächsten Test vollständig neu starten, damit die Änderungen geladen werden.
- Der Python-Testserver wurde zusätzlich als eigenständiges, auf den OPC-UA-Testbetrieb zugeschnittenes Unterprojekt nach `opc-ua-server/` ins GitHub-Sammelrepo aufgenommen. Enthalten sind der synthetische Daten-Generator, Servercode, Beispielkonfiguration, Tests und die Anleitung für `OPCUA_TEST_USERNAME` / `OPCUA_TEST_PASSWORD`. Virtuelle Python-Umgebungen und generierte private Zertifikate wurden ausgeschlossen; `opcua-certs/` ist ignoriert.
- Step-Dialog neu gegliedert: **Verbindung & Lesen** sowie **Sicherheit**. Polling-Checkbox ist standardmäßig aus; aus bedeutet ein Durchlauf. Bei aktiviertem Polling ist `poll count = 0` unbegrenzt, ein positiver Wert die Zahl vollständiger Durchläufe. Intervall wird nur zwischen Durchläufen verwendet und muss dann mindestens 1 ms betragen. Fehlt `pollingEnabled` im XML, ist Polling aus; ältere Pollcount-Werte werden nicht als Ersatz verwendet.
- Ursache des ignorierten Polling-Hakens gefunden: PDI serialisiert Booleans im KTR-XML als `Y`/`N`; `Boolean.parseBoolean("Y")` ergibt `false`. XML-Loader parst `Y`, `N`, `true`, `false` und `1` nun korrekt. Dieselbe Korrektur gilt für die Passwortspeicher-Option.
- Nutzer meldete weiterhin ignorierte Pollcount-Eingaben. Laufzeit liest Polling-Flag, Anzahl und Intervall jetzt einmal in `init()` ein und gibt die effektive Konfiguration sowie den Abschlusszähler im Spoon-Log aus. Dadurch ist der tatsächlich ankommende Step-Zustand sichtbar. Änderung wurde für Java 11 gebaut und lokal installiert; Tests wurden übersprungen.
- Spoon neu starten und im Transformationslog nach `OPC UA polling config loaded: enabled=..., configured count=..., configured interval=..., effective passes=...` sowie `OPC UA read completed after ... poll cycle(s)` sehen. Ein manueller Lauf mit Count 0 und 100 steht noch aus.
- Nutzer bestätigte, dass Polling nach dem Speichern der Transformation funktioniert. `OpcUaReadDialog.save()` markiert `OpcUaReadMeta` nach tatsächlichen Feldänderungen explizit mit `setChanged()`. Nutzer bestätigte anschließend, dass Spoon nun wie bei anderen Steps den geänderten Zustand bzw. Speichern-Hinweis anzeigt. Java-11-Build erfolgreich, lokal installiert und vom Nutzer in Spoon bestätigt.
- Installationsanleitung ergänzt: Bei vorhandenem Git-Klon vor dem Build `git fetch origin` und `git pull --ff-only origin main` ausführen; so wird klar zwischen ZIP/frischem Klon und bestehendem Checkout unterschieden.
- Neue Anleitung `docs/install-from-github.md` erklärt Quellcode-Download, Build und Integration in vorhandene PDI 9.4-Installationen. Build- und Installationsskripte akzeptieren nun `PDI_HOME`, `PDI_JAVA_HOME`, `MAVEN_BIN` und optional `PDI_MAVEN_REPO`.
- Anleitung für den sicheren Simulatorstart, Umgebungsvariablen, Zertifikatspfad und beide Passwortoptionen in `docs/local-setup.md` ergänzt; README und Fahrplan aktualisiert.

## Offene Punkte und nächste Schritte

1. XML-Speicherung der gebrowsten NodeId-Angaben beim Wiederöffnen einer `.ktr`-Transformation prüfen.
2. Simulator auf `Basic256Sha256_SignAndEncrypt` mit Testaccount konfigurieren und sichere Verbindung, ungültige Zugangsdaten, Zertifikatsfehler sowie `${OPCUA_PASSWORD}` manuell prüfen.
3. Fehler- und Stop-Verhalten für Verbindungsabbrüche und Polling sauber behandeln.
4. Nach erfolgreicher PDI-Integration Prozent-Deadband über `EURange`, danach typisierte Ausgabe und Schreiben priorisieren.
5. Sicheren Spoon-Lauf manuell prüfen und den lokalen Plugin-Arbeitsablauf für weitere Commits mit der GitHub-Unterordnerstruktur abstimmen.

## Commit-Pflege

Künftige lokale Commits bekommen eine Beschreibung zusätzlich zum Titel. Sie fasst Motivation, wichtige Änderungen und die tatsächlich ausgeführte Prüfung zusammen. Der erste MVP-Commit `e674c44` hat noch keinen Beschreibungstext; der Commit selbst bleibt unverändert.

## Referenzen

- Pentaho PDI Developer Guide: [Writing your own Pentaho Data Integration Plug-In](https://pentaho-public.atlassian.net/wiki/spaces/EAI/pages/364315125/Writing%2Byour%2Bown%2BPentaho%2BData%2BIntegration%2BPlug-In).
- PDI-Beispiele: `pentaho/pdi-sdk-plugins`; aktuelle Samples dienen der Plugin-Struktur, die installierte PDI-9.4-API ist maßgeblich.
- Eclipse Milo: `org.eclipse.milo:sdk-client:0.6.16`.
