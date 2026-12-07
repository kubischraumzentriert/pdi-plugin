# ADR-009: OPC-UA-Read-Qualität und Aufnahmelücken über den Fehlerpfad ausgeben

- Status: Proposed
- Datum: 2026-12-04

## Kontext

Der Read-Step gibt bisher Messwerte unabhängig von ihrer OPC-UA-Qualität über den normalen Zeilenstrom aus. Verbindungsunterbrechungen und Trigger-Queue-Überläufe werden im Log beschrieben, sind für nachgelagerte PDI-Schritte aber nicht strukturiert auswertbar. Die Erweiterung muss alte KTRs unverändert lassen und darf keine Messwertzeilen für nicht vorhandene Messungen erfinden.

## Entscheidung

- `Bad`-Status kann optional über `BaseStep.putError()` auf den nativen PDI-Fehlerpfad geleitet werden. `Uncertain` hat eine eigene Option und bleibt standardmäßig im normalen Strom. Die Klassifikation verwendet Statusbits; der ursprüngliche OPC-UA-Status und Eingangszeilen bleiben erhalten.
- Wenn Qualitätsrouting oder Lückenmeldungen aktiv sind, ist ein Fehlerpfad erforderlich. Ohne konfiguriertes Fehlerziel stoppt der Step vor dem Lesen mit einer klaren Meldung.
- Optionale Lückenereignisse verwenden denselben Fehlerpfad, aber eine Diagnosezeile mit `event_type=CAPTURE_GAP` und stabilen Ereigniscodes. Diese Zeile wird nie in den normalen Messwertstrom gegeben; ihre Messwertfelder sind leer.
- Ereigniscodes sind `OPCUA_BAD_STATUS`, `OPCUA_UNCERTAIN_STATUS`, `OPCUA_GAP_CONNECTION_OUTAGE` und `OPCUA_GAP_TRIGGER_QUEUE_OVERFLOW`. Die Codes stehen im nativen PDI-Fehlerfeld `error_codes`; Diagnoseereignisse enthalten sie zusätzlich in `event_code`.
- Verbindungsereignisse enthalten ausschließlich lokal beobachtete Fehler-/Wiederherstellungszeiten und deren Dauer. Sie behaupten keine Vollständigkeit und keine Verlustzahl. Queue-Ereignisse melden nur tatsächlich gezählte verworfene Trigger und werden pro neu beobachteter Zählerdifferenz einmal ausgegeben.
- Alle Optionen sind standardmäßig aus. Ohne neue KTR-Felder bleiben bisherige Ausgabe und Verhalten erhalten.

## Betrachtete Alternativen

- Status nur protokollieren: verworfen, weil nachgelagerte PDI-Schritte nicht zuverlässig filtern oder alarmieren könnten.
- Schlechte Messwerte still verwerfen: verworfen, weil Fehlerdaten und Eingangszeilen verloren gingen.
- Lücken als gewöhnliche Messwerte ausgeben: verworfen, weil sie mit gültigen Messungen verwechselt werden könnten.
- Verlustzahlen für Netzunterbrechungen schätzen: verworfen, weil weder abgedecktes Serverzeitfenster noch tatsächlich verlorene Werte bekannt sind.

## Konsequenzen

- Aktivierte Optionen erfordern einen nativen PDI-Fehlerpfad; ein fehlender Pfad ist ein Initialisierungsfehler.
- Bei aktivierter Lückenausgabe erhält das normale Output-Schema zusätzliche optionale Diagnosefelder, die für Messwerte leer sind. Bei deaktivierter Option bleibt das Schema unverändert.
- `capture_id` und die Anzahl abgeschlossener Aufnahmen ändern sich nicht, wenn Messwerte auf den Fehlerpfad geleitet werden.
- Diagnosecodes sind ein auswertbarer Schnittstellenvertrag und müssen bei späteren Änderungen kompatibel bleiben.

## Verteidigung und Evidence

- Unit-Tests prüfen Bad-/Uncertain-Statusbits inklusive Informationsbits, optionale Defaults, Legacy-XML ohne neue Tags, Speichern/Laden und die deduplizierte Zählung neuer Queue-Verluste.
- Versionierte Pan-KTRs prüfen Good/Bad/Uncertain bei einmaligem Sammellesen, dynamischen NodeIds, Trigger-Captures und Polling; CSV-Inhalte prüfen Status, Quellzeit, `capture_id`, Eingangszeilenkontext und stabile Fehlercodes.
- Ein Pan-Reconnect-Test stoppt und startet den synthetischen Testserver erneut. Er prüft genau ein `OPCUA_GAP_CONNECTION_OUTAGE`, leere unbekannte Verlustzahl, Rückkehr zum Betrieb und die unveränderte Poll-Anzahl.
- Die Evidenz und ihre Grenzen werden im Statusanker und Verteidigungsregister dokumentiert. Spoon und Windows werden getrennt nachgewiesen.

## Lokaler Nachweis am 5. Dezember 2026

- Java-11-Maven-Test: 64 Tests, 0 Fehler, 7 optionale Skips. Der `TriggerEventBufferTest` deckt Overflow-Zählung ab; `OpcUaReadDiagnosticsTest` prüft die einmalige Ausgabe neu hinzugekommener Drop-Zähler.
- `scripts/test-pan-read-diagnostics.sh`: alle sechs versionierten Pan-Szenarien bestanden. Die CSV-Inhalte bestätigen feste/dynamische NodeIds, Status-/Zeit-/Capture-Felder, Eingangszeilenkontext, getrennte Bad-/Uncertain-Routen, Trigger-Aufnahmezahlen, den Fehler bei fehlendem Fehlerziel und genau ein Reconnect-Ereignis. Alle 5 Poll-Zyklen wurden abgeschlossen; keine Verlustzahl für die Verbindungslücke wurde ausgegeben.
- Das ZIP `0.9.6-SNAPSHOT` wurde in die lokale Linux-PDI-9.4-Installation eingesetzt. Spoon-Dialogprüfung, Windows-Build/Pan und ein künstlich erzwungener Queue-Überlauf im Pan-Test sind offen; der Overflow-/Deduplizierungspfad ist unit-getestet.
