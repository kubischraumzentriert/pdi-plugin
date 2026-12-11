# Mehrere OPC-UA-Quellen an einem PDI-Server bündeln

Die Beispiel-KTR `src/test/resources/pdi/opcua-multi-source-diagnostics.ktr` verbindet zwei unabhängige OPC-UA-Read-Steps mit einem OPC-UA-Server-Step. Beide Zweige ergänzen das generische Feld `source_id` und laufen in denselben Server-Step. Für CSV oder andere Eingänge genügt dasselbe Eingabeformat; der Server-Step ist nicht an den Read-Step gebunden.

| Quelle | PDI-Feld am Server | Veröffentlichtes Ziel |
| --- | --- | --- |
| SourceA: Simulator `AccelX` | `source_id=SourceA`, `node_id=AccelX`, `value_native` | `TemperatureA` (`Double`) |
| SourceB: Simulator `Sequence` | `source_id=SourceB`, `node_id=Sequence`, `value_native` | `SequenceB` (`UInt64`) |

Das Mapping verwendet das Feld `source_id` zusammen mit `node_id`. Eine Zeile aktualisiert nur das Ziel für genau dieses Quellen-/NodeId-Paar. Ein Nullwert ist kein Schreibauftrag. Die Beispielserver-Variablen liegen im Namespace `urn:pentaho:pdi:opcua:multi-source`.

## Diagnose

Bei aktivierter Diagnose veröffentlicht der Server unter `Objects/Diagnose/<source_id>`:

- `LastInputAt` (`DateTime`): Empfangszeit der letzten nicht-leeren Messzeile am Gateway. Es ist keine Quellzeit.
- `SourceState` (`String`): nur durch ein optional konfiguriertes Eingabefeld mit `CONNECTED`, `DISCONNECTED` oder `UNKNOWN` gesetzt. Ohne explizites Signal bleibt der Wert `UNKNOWN`; ein erfolgreicher Messwert allein bedeutet nicht „verbunden“.
- `Freshness` (`String`): `UNKNOWN` vor dem ersten Messwert bei überwachtem Alter, `FRESH`, `STALE` oder `UNMONITORED` bei Maximalalter `0`.

Ein stiller Eingang ohne konfigurierte Altersgrenze wird nicht als gestört markiert. Erreichbarkeit des OPC-UA-Server-Endpunkts ist davon unabhängig. Der vorhandene Read-Step liefert derzeit kein fortlaufendes `source_state`-Feld. Seine optionalen Capture-Gap-Ereignisse sind Fehlerpfadereignisse nach erkannter Unterbrechung/Wiederverbindung und werden nicht als aktueller Quellenzustand interpretiert.

## Linux Pan-Regression

Voraussetzungen: JDK 11, Maven, PDI 9.4 und die versionierte Python-Umgebung unter `opc-ua-server/.venv`. Der anonyme Testsimulator auf `opc.tcp://127.0.0.1:4841/wii/` muss laufen. Das Skript startet eine zweite, temporäre Instanz mit derselben versionierten Simulator-Konfiguration auf einem dynamisch gewählten lokalen Port, verwendet beide Instanzen unverändert und beendet nur die selbst gestartete Instanz. Ein zusätzlicher aktiver Simulator, etwa auf 4842, bleibt unangetastet.

```bash
cd opc-ua-plugin
./scripts/build.sh
./scripts/install-local.sh
./scripts/test-pan-multi-source-diagnostics.sh
```

Spoon muss vor der Installation geschlossen sein. Für den Pan-Lauf wird SourceA auf fünf Poll-Zyklen begrenzt; danach bleibt der Simulator erreichbar, während keine neuen Eingangszeilen aus diesem Zweig kommen. Ein separater Milo-Clienttest prüft, dass `Freshness` für A `STALE` wird, `TemperatureA` und `LastInputAt` feststehen und `SequenceB` samt B-Eingangszeit weiterläuft. Beide `SourceState`-Werte bleiben `UNKNOWN`: Der Read-Step liefert kein fortlaufendes Quellenzustandsfeld. Der Test beendet keine der vorhandenen Simulatorinstanzen und behauptet daher keinen tatsächlichen Transportabbruch oder Wiederverbindungsnachweis. Unit-/Runtime-Tests prüfen zusätzlich `UNKNOWN`, `FRESH`, `STALE` und `UNMONITORED`.

Der Port für die zweite Simulatorinstanz wird dynamisch gewählt; `OPCUA_SOURCE_A_TEST_PORT` kann ihn festlegen. Der Gateway-Port wird ebenfalls frei ermittelt. Pan-Logs liegen im temporären Ordner unter `work/pdi-transformations/opcua-multi-source.*`. `OPCUA_SOURCE_B_ENDPOINT`, `PDI_HOME`, `PDI_JAVA_HOME`, `MAVEN_BIN`, `PDI_MAVEN_REPO` und `OPCUA_SERVER_PYTHON` können überschrieben werden. Die Transformation selbst ist portabel; nur die Quellendpunkte und der lokale Serverport sind zielabhängig.

## Echter Prozessabbruch und Wiederverbindung

`scripts/test-pan-multi-source-reconnect.sh` startet zwei eigene Simulatorprozesse auf dynamisch freien Loopback-Ports und eine temporäre Laufzeitkopie der Mehrquellen-KTR. SourceA liest `Sequence` nach `SequenceA` (`UInt64`), SourceB `AccelX` nach `AccelXB` (`Double`, synthetischer Versatz). Die Diagnose-Altersgrenze ist 2,5 Sekunden. Der Test stoppt nur seinen SourceA-Prozess, startet ihn am selben Endpoint neu und liest Werte sowie Diagnoseknoten mit einem unabhängigen asyncua-Client. Pan-, Simulator- und CSV-Ausgaben bleiben im temporären Ergebnisordner.

Voraussetzungen sind ein installiertes Plugin mit derselben Version wie `pom.xml`, PDI/Pan 9.4, Java 11 sowie eine Python-Umgebung mit `asyncua`. Start:

```bash
PDI_HOME=/path/to/data-integration \
PDI_JAVA_HOME=/path/to/jdk-11 \
OPCUA_TEST_SERVER_PYTHON=/path/to/python-with-asyncua \
./scripts/test-pan-multi-source-reconnect.sh
```

**Reconnect-Fix auf `chore/verify-multisource-reconnect` (Basis `60c05fe`), Plugin `0.12.0-SNAPSHOT`: bestanden.** Beim echten Stop des Source-A-Prozesses wurde protokolliert: `java.util.concurrent.ExecutionException: UaException: status=Bad_ConnectionClosed, message=connection closed`, Ursache `org.eclipse.milo.opcua.stack.core.UaException: connection closed`. Dieser temporäre Transportstatus war nicht als reconnectfähig klassifiziert. `Bad_ConnectionClosed` ist jetzt eng in die temporären Status aufgenommen. Regressionstests bestätigen zugleich, dass Zertifikatsfehler (`Bad_CertificateUntrusted`, `Bad_CertificateUriInvalid`) und Anmeldung (`Bad_IdentityTokenRejected`) nicht als transient gelten.

Der wiederholte Pan-Lauf mit dem installierten Kandidaten-ZIP bestätigte den Ablauf mit echten, getrennt stoppbaren Simulatorprozessen und einem externen asyncua-Client. Vor dem Ausfall las der Gateway `SequenceA=576`, `AccelXB=-922.0`; beide Status waren `Good`, beide Quellen `FRESH`. Nach dem Abbruch blieb A bei `SequenceA=576` und `LastInputAt=2026-12-11T19:44:50.796Z`; Diagnose `STALE`. Währenddessen änderte B sich von `-1045.0` auf `-900.0`, `LastInputAt` rückte vor und B blieb `FRESH`. Nach dem Neustart von A am selben Endpoint erschien `SequenceA=82`, `LastInputAt=2026-12-11T19:45:10.756Z`, `FRESH`; B blieb bei der Wiederaufnahme ebenfalls `FRESH`. `SourceState` blieb für A und B `UNKNOWN` und wird nicht aus `STALE` abgeleitet.

Nach bestätigter Wiederverbindung meldete der Reader genau einmal `OPCUA_GAP_CONNECTION_OUTAGE`. Der Runner wartet auf den Abschluss des PDI-Fehlerpfad-Sinks und stoppt danach den OPC-UA-Client und Pan; in der CSV nach dem Pan-Stopp stand genau eine Zeile für `Read SourceA Sequence.0`, mit beobachtetem Fenster und Dauer `19212 ms`. `dropped_trigger_count` blieb leer; es wurde keine Verlustzahl für den Transportausfall erfunden. Während Pan noch lief, war die Datei noch nicht geschrieben: PDI reicht die Fehlerzeile beim Abschluss des Read-Steps in den Fehlerpfad weiter. Der Server-Step bleibt nach Ende seiner Eingabe absichtlich erreichbar, daher stoppt der Runner ihn erst nach Abschluss des Error-Sinks.

Für die Wiederholung sind Java 11, PDI 9.4, das Kandidaten-Plugin derselben POM-Version und eine Python-Umgebung mit `asyncua` erforderlich. Der Runner verwendet zwei eigene dynamische Loopback-Ports für Simulator A/B sowie einen dynamischen Gateway-Port. Er ändert oder beendet keine schon laufenden Simulatoren. Er setzt für die eigene KTR 300 Poll-Zyklen bei 250 ms, damit der Fehlerpfad nach der Wiederverbindung vollständig geschlossen werden kann. `RUN_DIR` im Ergebnis zeigt auf die Logs, temporäre KTR und Gap-CSV.

Für den ergänzenden Fall, in dem **beide verbundenen Quellen vorübergehend keine Zeile liefern**, den Runner mit `./scripts/test-pan-multi-source-diagnostics.sh both-silent` starten. Dabei pollt jeder Read-Step alle sechs Sekunden; beide Diagnose-Altersgrenzen sind im Laufzeit-KTR auf eine Sekunde gesetzt. Ein separater Milo-Client wartet auf die ersten Eingangszeiten und prüft, dass beide Frischewerte vor dem nächsten Poll unabhängig zu `STALE` wechseln und sich die Eingangszeiten währenddessen nicht ändern.

Windows-Pan und Speichern/Wiederöffnen der Diagnosekonfiguration in Windows- oder Linux-Spoon sind separat zu prüfen.
