# OPC UA Analyze: Inventur und Aktivitätsanalyse

`OPC UA Analyze` ist ein zusätzlicher, rein lesender Input-Step für PDI. Er öffnet keinen Scan beim Öffnen des Spoon-Dialogs. Der Lauf beginnt erst bei Ausführung der Transformation; Verbindung, Analyse und Beobachtung werden beim Stop wieder beendet. Beide Beispiele verwenden den vorhandenen **JSON Output**-Step und den unveränderten lokalen Simulator.

## Simulator und Pan starten

In einem Terminal im Repository-Hauptverzeichnis den anonymen Testsimulator starten und laufen lassen:

```bash
cd opc-ua-server
./.venv/bin/wii-remote-adapter --config config.pdi-test.toml
```

Der konfigurierte Endpoint ist `opc.tcp://127.0.0.1:4841/wii/`. Falls die virtuelle Umgebung noch fehlt, zuvor im selben Verzeichnis `uv sync` ausführen.

In einem zweiten Terminal aus `opc-ua-plugin/` die Inhaltsregressionen mit Java 11 ausführen:

```bash
PDI_HOME=/path/to/data-integration \
PDI_JAVA_HOME=/path/to/jdk-11 \
./scripts/test-pan-analyze.sh
```

Der Runner benötigt das Plugin-ZIP der aktuellen Version unter `PDI_HOME/plugins/pdi-opcua-plugin`. Er ruft drei versionierte KTR-Läufe mit Pan auf, prüft die erzeugten JSON-Daten inhaltlich und legt temporäre KTR-Ausgaben/Logs unter `work/pdi-transformations/opcua-analyze.*` ab. `OPCUA_ANALYZE_ENDPOINT` kann den Endpoint überschreiben.

Die Fixtures sind:

- `src/test/resources/pdi/opcua-analyze-inventory.ktr`
- `src/test/resources/pdi/opcua-analyze-activity.ktr`

Für einen einzelnen Lauf kann dieselbe KTR manuell mit Pan, `-param:OPCUA_ANALYZE_ENDPOINT=...` und `-param:OPCUA_ANALYZE_OUTPUT=/tmp/analyze-result` gestartet werden. Die `.ktr` enthält bereits den nativen JSON-Output-Step.

## V1: Inventory

Inventory startet mit einer kommaseparierten NodeId-Liste oder einem Startknoten. Bei einem Startknoten traversiert der Step hierarchische Referenzen in Breite, einschließlich des Startknotens selbst. Ohne Startknoten werden nur die angegebenen NodeIds beschrieben; es wird nicht rekursiv gebrowst. Der Spoon-Dialog begrenzt maximale Tiefe, Knotenzahl und Laufzeit. Beim Erreichen einer Grenze bleiben die bereits gewonnenen Zeilen erhalten und tragen `scan_complete=false` sowie einen maschinenlesbaren `analysis_status` wie `LIMIT_NODE_COUNT`, `LIMIT_DEPTH`, `LIMIT_RUNTIME` oder `BROWSE_FAILED`. Ein expliziter PDI-Abbruch wird als `CANCELLED` ausgegeben.

Ist **Variablen-Lesetest aktivieren** gesetzt, prüft der Step jede gefundene Variable. Ein optionaler Solltyp wird gegen den deklarierten OPC-UA-Datentyp jeder geprüften Variable verglichen. Er gilt einheitlich für die gewählte NodeId-Menge beziehungsweise die durchsuchte Hierarchie.

| Ausgabe | Bedeutung |
|---|---|
| `namespace_uri`, `node_id` | Namespace-URI plus URI-basierte NodeId, z. B. `nsu=urn:raspberry:wii-remote-adapter|s=Sequence`. |
| `browse_path`, `browse_name`, `node_class` | Pfad relativ zum Startknoten, OPC-UA-Browse-Name und Klasse. Bei expliziten Einzel-NodeIds ist der Pfad nur der Browse-Name. |
| `data_type`, `description`, `engineering_unit` | Servermetadaten, soweit vorhanden und lesbar. Fehlende optionale Beschreibung/Einheit bleibt leer. |
| `read_test` | `NOT_TESTED`, `READABLE`, `READABLE_UNCERTAIN`, `NO_READ_RIGHT`, `NOT_FOUND`, `UNREADABLE` oder `TYPE_MISMATCH`. |
| `expected_type`, `actual_type` | Konfigurierter Solltyp und deklarierter Datentyp. |
| `last_status` | Unveränderter Statuscode des letzten Lesetests, soweit der Server einen Status lieferte. |
| `analysis_status`, `analysis_result`, `scan_complete`, `scan_duration_ms` | Vollständigkeitsstatus, Ergebnis und tatsächliche Laufzeit der Inventur. |

`NO_READ_RIGHT` und `NOT_FOUND` werden anhand der OPC-UA-Fehlercodes erkannt. Andere Lese- oder Browsefehler bleiben `UNREADABLE` beziehungsweise `BROWSE_FAILED`; sie werden nicht als fehlender Knoten ausgegeben.

Das versionierte Pan-Beispiel untersucht `WiiRemote` und prüft unter anderem `Sequence` als `UInt64`/`READABLE`. Für einen absichtlich kurzen Lauf setzt der Regression-Runner `maxNodes=4`; diese vier JSON-Zeilen bleiben vorhanden und werden als unvollständig markiert. Im Fixture ist `UInt64` als Solltyp gesetzt, sodass der `String`-Knoten `AdapterId` den kontrollierten Status `TYPE_MISMATCH` liefert.

## V2: Activity

Activity ignoriert den Startknoten und beobachtet ausschließlich die expliziten NodeIds aus dem Variablenfeld. Die Probeintervall- und Beobachtungsdauer werden in Millisekunden angegeben. Reads erfolgen seriell und im konfigurierten Intervall, soweit die Antwortzeiten des Servers das zulassen. Jede Ausgabezeile enthält die konfigurierte und tatsächlich verstrichene Beobachtungsdauer.

Die erste Probe setzt die Baseline für Status und Quellzeit. Für Werte ist die erste lesbare Probe die Baseline; eine fehlerhafte Erstprobe und die erste spätere lesbare Probe werden nicht als Wertänderung gezählt. `value_changes`, `status_changes` und `source_timestamp_progress` werden unabhängig voneinander gezählt. Ein SourceTimestamp-Fortschritt zählt nur bei strikt steigendem Quellzeitwert; fehlende Zeitstempel erhöhen `missing_source_timestamps`, ohne den Vergleich mit dem letzten bekannten Zeitstempel zu verwerfen. Nicht lesbare Proben und deutliche Verzögerungen zwischen Beobachtungszyklen stehen separat in `unreadable_samples` und `observation_gaps`. Ein expliziter PDI-Stop setzt `analysis_status=CANCELLED`; andere unvollständige Beobachtungen werden als `INCOMPLETE` markiert. `scan_complete=false` und `analysis_result=INCOMPLETE` kennzeichnen unvollständige Ausgaben. Bei gültigen Proben und null Wertänderungen lautet das Ergebnis `UNCHANGED_IN_WINDOW`.

Die versionierte KTR beobachtet die laufende Simulatorvariable `Sequence` und die konstante `AdapterId`. Ein kontrollierter JUnit-Test prüft zusätzlich, dass ein reiner Statuswechsel oder SourceTimestamp-Fortschritt nicht als Wertänderung gezählt wird; die erste Probe bleibt jeweils Baseline.

## Geprüfter Lauf auf Linux

Am 8. Dezember 2026 lief der Java-11-Maven-Build mit **85 Tests, 0 Fehlern, 9 optionale Skips**. Danach führte der Pan-Runner die drei KTR-Läufe aus und prüfte JSON-Felder und Inhalte:

- vollständige Inventur: 28 Zeilen, `WiiRemote/Sequence`, `UInt64`, `READABLE`, Good-Status; außerdem `AdapterId` als `TYPE_MISMATCH` für den Solltyp `UInt64`;
- Limit-Inventur: vier erhaltene JSON-Zeilen, jeweils `scan_complete=false` und `analysis_status=LIMIT_NODE_COUNT`;
- Aktivität: zwei JSON-Zeilen, `Sequence` mit 13 gezählten Wertänderungen, einem Statuswechsel und 14 SourceTimestamp-Fortschritten; konstante `AdapterId` mit null Wertänderungen und `UNCHANGED_IN_WINDOW`. Die effektive Beobachtungsdauer betrug 1520 ms.

Im letzten Aktivitätslauf trat eine kurzzeitige `Bad_Timeout`-Probe für `Sequence` auf. Sie wurde als `unreadable_samples=1` und `status_changes=1` ausgegeben, ohne das Ergebnis der übrigen Beobachtungen zu verwerfen.

Der Simulator wurde mit `config.pdi-test.toml` gestartet, weil Port 4841 frei war. Er bleibt für Spoon-Tests aktiv. Spoon-Moduswechsel sowie Speichern/Wiederöffnen und Windows-Build/Pan/Spoon sind separat noch nicht geprüft.
