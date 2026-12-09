# PDI OPC UA Plugin

Ein Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo.

## Status

Release **0.11.2** enthält die Steps **OPC UA Read**, **OPC UA Analyze**, **OPC UA Write**, **OPC UA Server** und **OPC UA Model Server**. Release **0.1.0** des Steps **OPC UA Read** unterstützte Einzel-Lesevorgang, Polling und optionalen Trigger-Modus über eine Milo-Subscription. Release **0.11.2** ergänzt den rein lesenden **OPC UA Analyze**-Step mit begrenzter Inventur und zeitlich begrenzter Aktivitätsanalyse sowie den **OPC UA Model Server** mit einer lokalen NodeSet2-Instanz für 1.035 Filling und 1.040 Casting. Analyze unterscheidet eine einzelne lesbare Probe ausdrücklich von einem bestätigten unveränderten Zeitfenster; Read kann schlechte Messwerte optional auf den PDI-Fehlerpfad und beobachtete Aufnahmelücken als Diagnoseereignisse ausgeben. Der flache **OPC UA Server** bündelt Daten mehrerer Quellen in einem Endpunkt und serialisiert pro Quelle Eingangszeit, Frischeberechnung und Veröffentlichung. Der **OPC UA Write**-Step bietet Browse-Auswahl, manuelles Schreiben oder Eingangszeilen. Read, Write, Analyze sowie flacher und Model Server bieten Hilfe-Buttons zu den formatierten GitHub-Anleitungen. Zielumgebung ist PDI CE 9.4.0.0-343 mit Java 11; Status und Prüfnachweise stehen in [CHANGELOG.md](CHANGELOG.md), [Model Server V1](docs/model-server-v1.md) und im [Statusanker](statusanker.md).

Das GitHub-Sammelrepository ist [`kubischraumzentriert/pdi-plugin`](https://github.com/kubischraumzentriert/pdi-plugin). Dort liegt dieses Plugin in `opc-ua-plugin/`; der Testserver liegt daneben in `opc-ua-server/`.

## Funktionen

- **OPC UA Analyze** ist ein separater, rein lesender Step. **Inventory** durchsucht ausschließlich explizite NodeIds oder einen gewählten Startknoten und begrenzt Tiefe, Knotenzahl und Laufzeit; optional prüft er Variablenlesbarkeit und Solltyp. **Activity** beobachtet nur ausdrücklich gewählte Variablen für eine feste Dauer und zählt Wertänderungen, Statuswechsel und SourceTimestamp-Fortschritt getrennt. Die Ausgabe und Pan-Beispiele sind in [OPC UA Analyze](docs/examples/opcua-analyze.md) beschrieben.

- **OPC UA Write** ist ein eigener Step, getrennt vom Read-Step. Im Einzelknotenmodus wählst du eine Variable per Browse aus und gibst den Wert und Datentyp an; genau ein Write wird pro Transformation ausgeführt. Alternativ verwendet der Eingangszeilenmodus NodeId, optional Namespace, Wert und Datentyp je Zeile aus dem Vorgänger-Step. Beide Modi liefern `opcua_write_node_id`, `opcua_write_data_type`, `opcua_write_status` und `opcua_write_success`. Browse verwendet dieselben Sicherheitsdaten wie der Write-Step und zeigt erfolgreiche Verbindung sowie strukturierte Fehlerdiagnosen. Details und Grenzen: [ADR-007](../docs/adr/ADR-007-separater-opcua-write-step.md).

- **OPC UA Server** veröffentlicht ausdrücklich definierte, lesbare Variablen unter `Objects → PDI`. Je Tabellenzeile legst du NodeId, Anzeigename, OPC-UA-Datentyp, Wertefeld, Startwert und optional die zugehörige Quell-NodeId fest. Über ein Eingangs-NodeId-Feld aktualisiert jede Zeile genau die passende Servervariable. Felder des Vorgänger-Steps werden vorgeschlagen. Nur konfigurierte NodeIds werden angelegt; Eingangszeilen können keine neuen Knoten erzeugen. Das erste Informationsmodell ist generisch; Companion-Spezifikationen können später optional ergänzt werden. Laufzeit- und Sicherheitsgrenzen stehen in [OPC UA Server-Step](docs/opcua-server-step.md) und [ADR-008](../docs/adr/ADR-008-opcua-server-step.md).

- **OPC UA Model Server** lädt ein versioniertes lokales NodeSet2-Modell mit konkreten Instanzknoten und stellt es vor dem ersten Eingang bereit. Eine Bindung ordnet `(source_id, source_node_id)` einem PDI-Feld und einer typisierten Ziel-NodeId samt Namespace-URI zu. V1 unterstützt ausdrücklich nur den in [Model Server V1](docs/model-server-v1.md) beschriebenen sicheren Importumfang und meldet nicht unterstützte Modellkonstrukte als Fehler; es behauptet keine vollständige Machinery-Konformität.

- Der Dialog ist in **Verbindung & Lesen**, **Trigger & Subscription** und **Sicherheit** gegliedert.
- Endpoint, Namespace-URI und kommaseparierte String-NodeIds sind konfigurierbar. Polling ist optional: aus bedeutet ein Durchlauf; an bedeutet eine positive Polling-Anzahl oder `0` für unbegrenzte Durchläufe, mit Intervall dazwischen.
- Eine manuelle NodeId mit Namespace-Index verwendet die OPC-UA-Form `ns=<Index>;s=<Kennung>` oder `ns=<Index>;i=<Zahl>`, zum Beispiel `ns=2;s=MyNode`. Zwischen Index und Kennung steht ein Semikolon. Die Browse-URI-Kurzform sieht anders aus, zum Beispiel `nsu=urn:example:controller|s=MyNode`: Hier trennt ein Pipe-Zeichen Namespace-URI und Kennung. `nsu=` wird beim Lesen über die Namespace-Tabelle des Servers aufgelöst; die URI-Form ist stabiler als ein Index.
- Der Step löst die Namespace-URI zur Laufzeit auf und verbindet sich mit Eclipse Milo 0.6.16.
- **Browse…** öffnet den Server-Adressraum unter `Objects`; Variablen lassen sich auswählen und übernehmen. Ausgewählte NodeIds speichern ihre Namespace-URI, nicht nur den veränderlichen Namespace-Index.
- **Preview** liest die konfigurierte Node-Liste einmal und zeigt die Ausgabezeilen, Status, Quellzeitstempel und Datentyp in einer Tabelle.
- Wählbare OPC-UA-Security-Policies: `None`, `Basic256Sha256`, `Aes128_Sha256_RsaOaep` und `Aes256_Sha256_RsaPss`; dazu `Sign` oder `SignAndEncrypt`.
- `Basic128Rsa15` ist zusätzlich als Legacy-Policy für Kompatibilität auswählbar. Das Plugin warnt und verlangt eine Bestätigung; moderne Policies sind vorzuziehen.
- Benutzername/Passwort sind für sichere Policies möglich. Das Passwortfeld ist maskiert. Zertifikatsprüfung erfolgt über ein vom Nutzer ausgewähltes Serverzertifikat; der Client erstellt seine Anwendungsidentität lokal unter `KETTLE_HOME/opcua-security`.
- **Trust-All** akzeptiert bei sicheren Endpoints jedes Serverzertifikat, ist standardmäßig aus, muss bestätigt werden und wird in der Transformation gespeichert. Es ist nur für kontrollierte Tests gedacht. Bei `None` wird die Option ignoriert.
- Verbindungsfehler zeigen eine nach Zugangsdaten bereinigte Java/Milo-Ursachenkette, Server- und Transport-Endpoint sowie Prüfhilfen. Wenn der konfigurierte Endpoint eine IP enthält und der Server einen anderen Hostnamen zurückmeldet, wird für den Transport die konfigurierte Endpoint-URL verwendet.
- Passwortspeicher: PDI-`Encrypted` oder Referenz wie `${OPCUA_PASSWORD}`. PDI-`Encrypted` wird von Pentaho reversibel verschleiert, ist kein kryptografischer Schutz und kein Hash. Für produktive Deployments kann die Variable aus der Laufzeitumgebung bereitgestellt werden.
- Optional kann im eigenen Register **Trigger & Subscription** ein Trigger-Knoten gewählt werden. Nach der initialen Baseline löst jede Wertänderung ein gemeinsames Lesen aller ausgewählten Datenknoten aus. Bei Deadband `0` werden Wertänderungen ohne serverseitigen Filter gemeldet. Ein positives absolutes Toleranzband meldet numerische Änderungen nur, wenn der Betrag der Wertänderung **größer** als der Grenzwert ist: `1` unterdrückt deshalb Änderungen um genau `+1` oder `-1`. Das Subscription-Intervall ist der angeforderte Zustellzyklus; der Server kann mehrere gepufferte Änderungen gesammelt liefern.
- `Polling count` beziehungsweise `Trigger capture count` begrenzt vollständige Durchläufe oder Trigger-Aufnahmen; `0` bedeutet unbegrenzt. Trigger- und Polling-Modus schließen sich gegenseitig aus.
- Bei einem Transport- oder Sessionabbruch während der Transformation baut der Step die Verbindung und eine Trigger-Subscription automatisch neu auf. Die Wartezeit steigt von 1 Sekunde exponentiell bis auf 30 Sekunden. Im Trigger-Modus prüft der Step bei ausbleibenden Ereignissen alle 5 Sekunden die Verbindung. Logs nennen fehlgeschlagene Wiederverbindungen und weisen auf mögliche Datenlücken während der Unterbrechung hin. Ungültige Zugangsdaten, Zertifikate oder NodeIds werden als Konfigurationsfehler gemeldet, nicht endlos wiederholt.
- Für jede gelesene Node wird eine PDI-Zeile ausgegeben. `value` und `source_timestamp` behalten ihr bisheriges Textformat. Zusätzlich enthält `value_native` den nativen, PDI-serialisierbaren Java-Wert, `value_type` den OPC-UA-Datentyp und `source_time` den vom Server gelieferten Quellzeitstempel als PDI-Datum. OPC-UA-Unsigned-Zahlen werden ohne Werteverlust auf Java-Zahltypen abgebildet; Arrays werden zu serialisierbaren Listen. Nicht unterstützte strukturierte Werte haben einen Textwert in `value_native`, während `value_type` den Ausgangstyp angibt. Zeilen derselben Momentaufnahme teilen eine `capture_id`; sie kennzeichnet den gemeinsamen Read-Zyklus und garantiert keine identischen Quellzeitstempel oder einen atomaren Anlagen-Snapshot.
- Optional kann **NodeIds aus eingehenden Zeilen beziehen** aktiviert werden. Jede Eingangszeile muss ein konfiguriertes NodeId-Feld und ein eigenes Namespace-URI-Feld enthalten. Das Paar wird gemeinsam gegen den OPC-UA-Server aufgelöst. Die Eingangszeilen werden vor der ersten Ausgabe gepuffert; Polling liest bei jedem Zyklus den gesamten Satz, Trigger-Snapshots lesen ihn bei jeder Aufnahme. Eingangs-Spalten werden durchgereicht und die OPC-UA-Ausgabefelder erhalten das Präfix `opcua_`. Die eingehende Liste muss endlich sein und wird im Arbeitsspeicher gehalten.
- Browse bietet eine adressraumweite Teiltextsuche nach Variablennamen oder NodeId unterhalb von `Objects`; Groß-/Kleinschreibung wird ignoriert. Treffer erscheinen während des Scans und können sofort ausgewählt oder übernommen werden. Der Dialog zeigt die Zahl der bereits geprüften Knoten und erlaubt den Abbruch. Treffer können im NodeId-Browser mehrfach ausgewählt und gemeinsam übernommen werden; die Trigger-Node-Auswahl bleibt einzeln. Die Suche ist auf Tiefe 16, 10.000 geprüfte Knoten und 1.000 Treffer begrenzt.
- Trigger-Modus nutzt eine Subscription nur für den Auslöser und liest dann alle ausgewählten Knoten als Snapshot; dadurch werden auch unveränderte Datenknoten erfasst. Wenn der Trigger-Knoten selbst ausgewählt ist, stammt seine ausgegebene Zeile aus genau der dazugehörigen Subscription-Benachrichtigung. So bleiben gepufferte Sequenzwerte unterscheidbar, auch wenn Benachrichtigungen gesammelt eintreffen.

## OPC UA Read: Fehler und Aufnahmelücken

Im Register **Fehler & Diagnose** sind alle drei Optionen standardmäßig ausgeschaltet, damit bestehende Transformationen dieselben Zeilen wie bisher liefern. Für jede aktivierte Option muss am Read-Step ein nativer PDI-Fehlerpfad eingerichtet sein. Fehlt er, stoppt der Step vor dem Lesen mit einer klaren Konfigurationsmeldung.

- **Bad** kann optional in den Fehlerpfad geleitet werden. **Uncertain** hat eine eigene Option und bleibt standardmäßig im normalen Datenstrom. `Good` läuft normal weiter. Die Einstufung verwendet die OPC-UA-Statusbits; der originale Statuswert bleibt in `status` beziehungsweise `opcua_status` erhalten.
- Ein Fehlerdatensatz enthält die bestehende Messwertzeile einschließlich NodeId, Status, verfügbarer Quellzeit, `capture_id` und bei dynamischen NodeIds der vollständigen Eingangszeile. PDI hängt seine konfigurierten Fehlerfelder wie `error_count`, `error_desc`, `error_fields` und `error_codes` an. Stabile Messwertcodes sind `OPCUA_BAD_STATUS` und `OPCUA_UNCERTAIN_STATUS`.
- **Aufnahmelücken melden** ist separat und standardmäßig aus. Es gibt keine Diagnosezeile im normalen Messwertstrom. Auf dem Fehlerpfad sind Ereignisse durch `event_type=CAPTURE_GAP` und `event_code` unterscheidbar; `error_codes` enthält denselben stabilen Code. Die Diagnosefelder heißen `event_step_instance`, `event_observed_at`, `observed_outage_start`, `observed_outage_end`, `observed_outage_duration_ms` und `dropped_trigger_count`. `event_observed_at` bezeichnet den lokalen Zeitpunkt, an dem der Step das Ereignis beobachtet und meldet.
- Eine wiederhergestellte Verbindung erzeugt `OPCUA_GAP_CONNECTION_OUTAGE`. Start und Ende sind die lokal beobachtete Fehler- und Wiederherstellungszeit; sie behaupten kein exaktes Anlagen-Ausfallfenster. `dropped_trigger_count` bleibt leer, weil der Netzwerkverlust keine gemessene Zahl verworfener Werte liefert. Die Ereignisbeschreibung sagt ausdrücklich, dass Vollständigkeit unbekannt ist.
- Ein nachgewiesener Trigger-Queue-Überlauf erzeugt `OPCUA_GAP_TRIGGER_QUEUE_OVERFLOW` einmal pro neu beobachteter Zählerdifferenz. Nur hier ist `dropped_trigger_count` gesetzt; ein unbekanntes Zeitfenster bleibt leer. Reconnect-Ereignisse bestätigen nicht, dass während der Unterbrechung alle Werte angekommen sind.

Die versionierten Qualitäts- und Reconnect-KTRs sowie der lokale synthetische Testserver liegen in `src/test/resources/pdi/` und `../opc-ua-server/tests/support/`. Der Headless-Nachweis läuft mit `scripts/test-pan-read-diagnostics.sh`; er prüft die CSV-Inhalte der normalen und der nativen Fehlerausgabe.

## Voraussetzungen

- PDI CE 9.4.0.0-343 (lokal entpackt, nicht Teil dieses Repositories)
- JDK 11 für den Build (System-Java muss nicht geändert werden)
- Maven 3.6 oder neuer und Netzwerkzugriff auf Maven Central
- Die SWT-Datei der lokalen PDI-Installation für Windows x64 oder Linux x86_64

Die lokale zentrale Maven-Installation wird mit `mvn` aufgerufen. Für PDI 9.4 muss der Build trotzdem JDK 11 verwenden; die globale Maven-Installation ändert die aktive Java-Version nicht.

## Lokale Installation

PDI liegt außerhalb dieses Repositories unter `../../work/pdi-runtime/data-integration`. Der Runtime-Ordner ist absichtlich nicht versioniert.

Die Start- und Einrichtungshinweise stehen in [docs/local-setup.md](docs/local-setup.md).

Eine Schritt-für-Schritt-Anleitung für authentifizierte, verschlüsselte Simulatorverbindungen steht ebenfalls dort.

Für das Herunterladen aus GitHub und die Integration in eine vorhandene PDI-Installation siehe [docs/install-from-github.md](docs/install-from-github.md).

## Bauen

Build und Installation verwenden `PDI_HOME` (data-integration) und `PDI_JAVA_HOME` (JDK 11). Windows verwendet `build.bat`/`install-local.bat`; Linux verwendet `build.sh`/`install-local.sh`.

Windows PowerShell aus `opc-ua-plugin/`:

```powershell
$env:PDI_HOME = 'C:/Pfad/zu/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
.\scripts\build.bat
.\scripts\install-local.bat
```

Linux aus `opc-ua-plugin/`:

```sh
./scripts/build.sh
./scripts/install-local.sh
```

Der Development-Build führt die JUnit-Unit-/Regressionstests aus. Das Plugin-ZIP landet unter `target/pdi-opcua-plugin-<version>.zip`, wobei `<version>` aus der `pom.xml` kommt; das veröffentlichte Release `v0.1.0` bleibt unverändert verfügbar.

Den Integrationstest gegen den laufenden lokalen Simulator explizit starten:

```bash
OPCUA_INTEGRATION_TEST=true JAVA_HOME=../../work/tools/java11 \
  ../../work/tools/maven/bin/mvn -Dmaven.repo.local=../../work/m2 \
  -Dtest=OpcUaTriggerReaderIntegrationTest test
```

Wiederholbare PDI-Laufzeitregressionen mit `pan` starten. Dafür muss derselbe Simulator erreichbar sein. Beide Runner verwenden dieselben versionierten KTR-Fixtures; `OPCUA_TEST_ENDPOINT` überschreibt bei Bedarf die Simulatoradresse (zum Beispiel die WSL-IP):

```bash
./scripts/test-pan-regression.sh
```

```powershell
$env:PDI_HOME = 'C:/Pfad/zu/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
$env:OPCUA_TEST_ENDPOINT = 'opc.tcp://localhost:4841/wii/'
.\scripts\test-pan-regression.ps1
```

Die ausführbaren KTR-Fixtures liegen unter `src/test/resources/pdi/`. Beide Plattformrunner prüfen Deadband `0`, positives Deadband `0.5`, gebündelte Benachrichtigungen bei einem 5-Sekunden-Intervall (Triggerwerte müssen je Capture verschieden bleiben), endliches Polling, unbegrenzte Trigger-Aufnahme bis zum äußeren Stop sowie exakte Count-Zahlen und `capture_id`-Gruppierung. Der optionale Milo-Integrationstest kann mit `OPCUA_INTEGRATION_TEST=true` aktiviert werden.

Zum Ablegen in der lokalen PDI-Installation (Spoon vorher schließen):

```bash
./scripts/install-local.sh
```

Der Step liest kommaseparierte NodeIds, pro Abfrage eine Zeile je Node. Manuell eingegebene IDs verwenden die konfigurierte Namespace-URI; im Browser ausgewählte IDs tragen ihre eigene URI. Alternativ bezieht er NodeId/Namespace-URI-Paare aus den konfigurierten Feldern eingehender Zeilen und gibt deren übrigen Spalten mit den OPC-UA-Ergebnissen weiter. Standardmäßig ist `Sequence` aus dem lokalen Simulator konfiguriert. Für bestehende Transformationen bleiben `value` und `source_timestamp` Textfelder; `value_native`, `value_type` und `source_time` liefern zusätzlich die typisierte Ausgabe.

## Commits

Commits erhalten künftig einen kurzen Titel und einen Beschreibungstext mit Zweck, wesentlichen Änderungen und Prüfergebnis. Zum Beispiel:

```text
Harden OPC UA step initialization

Exclude PDI-provided SLF4J from the plugin bundle to avoid a classloader
conflict. Rebuild and install the plugin; verify a Sequence read in Spoon.
```

Prüfergebnisse müssen konkret benannt werden: etwa Build erfolgreich, manuelle Spoon-Ausführung erfolgreich oder Tests nicht ausgeführt. Der lokale MVP-Commit `e674c44` hat nur einen Titel und keinen Beschreibungstext.
