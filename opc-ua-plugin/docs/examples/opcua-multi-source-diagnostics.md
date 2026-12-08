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

Für den ergänzenden Fall, in dem **beide verbundenen Quellen vorübergehend keine Zeile liefern**, den Runner mit `./scripts/test-pan-multi-source-diagnostics.sh both-silent` starten. Dabei pollt jeder Read-Step alle sechs Sekunden; beide Diagnose-Altersgrenzen sind im Laufzeit-KTR auf eine Sekunde gesetzt. Ein separater Milo-Client wartet auf die ersten Eingangszeiten und prüft, dass beide Frischewerte vor dem nächsten Poll unabhängig zu `STALE` wechseln und sich die Eingangszeiten währenddessen nicht ändern.

Windows-Pan und Speichern/Wiederöffnen der Diagnosekonfiguration in Windows- oder Linux-Spoon sind separat zu prüfen.
