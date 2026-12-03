# ADR-005: Dynamische NodeIds aus PDI-Zeilen

- Status: Proposed
- Datum: 2026-12-02

## Kontext

Der OPC-UA-Read-Step soll Nodes nicht nur aus einer statischen Konfiguration lesen, sondern auch NodeIds je Eingangszeile erhalten. Polling und Trigger-Snapshots müssen für jeden vollständigen Durchlauf denselben Knotensatz verwenden. Zugleich soll der Step den Kontext der Eingangszeile an den nächsten Step weitergeben.

## Entscheidung

Ein optionaler Modus bezieht NodeIds aus eingehenden Zeilen. Eine Adresse kann direkt vollständig in der NodeId-Spalte stehen: `ns=<Index>;...` oder `nsu=<URI>;...` (beim Browse weiterhin URI-basiert gespeichert). Alternativ enthält die Zeile eine NodeId plus ein optionales Namespace-Feld, dessen Inhalt als URI oder – ausdrücklich ausgewählt – als Namespace-Index interpretiert wird. Die URI ist bevorzugt, weil der Index in der Namespace-Tabelle des Servers gilt und sich ändern kann. Der Step puffert die endliche Eingabe einmal vollständig, löst alle Adressen auf und gibt für jeden gelesenen Node dessen Eingangszeile plus OPC-UA-Felder mit `opcua_`-Präfix aus. Polling-Zyklen und Trigger-Aufnahmen lesen jeweils den vollständigen gepufferten Satz. Die statische NodeId-Konfiguration bleibt der Standard.

Eingaben, die nicht enden, werden für diesen Modus nicht unterstützt: Ohne Ende kann der Step weder den Knotensatz vervollständigen noch den ersten vollständigen Snapshot ausgeben. Das Puffern beansprucht Arbeitsspeicher proportional zur Zahl und Größe der Eingangszeilen.

## Betrachtete Alternativen

- Eingangszeilen unmittelbar einzeln lesen und ausgeben: verworfen, weil bei Polling und Trigger-Aufnahmen kein vollständiger Knotensatz pro Zyklus/Snapshot garantiert wäre.
- OPC-UA-Felder ohne Präfix direkt an die Eingabespalten anhängen: verworfen, weil Namenskonflikte mit beliebigen Eingabeschemata wahrscheinlicher werden.
- Namespace-Indizes als bevorzugte gespeicherte Adresse verwenden: verworfen, weil sie sich in der Namespace-Tabelle des Servers ändern können; sie bleiben als optionale Eingabe für dynamische Quellen verfügbar.

## Konsequenzen

- Dynamische Adresslisten können in vorgelagerten PDI-Steps erzeugt werden; zusätzliche Spalten wie Anlagenkennung oder Pfad bleiben in der Ergebniszeile erhalten.
- Ausgabefeldnamen im dynamischen Modus unterscheiden sich bewusst vom statischen Modus (`opcua_node_id`, `opcua_value` usw.).
- Der Modus setzt eine endliche Eingabe voraus und puffert sie vollständig im Speicher.

## Verteidigung und Evidence

- `OpcUaInputRowTest` prüft die Auflösung und Kopie der Eingangszeilen sowie aussagekräftige Fehler für fehlende oder leere NodeIds. Die neu ergänzte direkte `ns=`-/`nsu=`-Syntax und der Indexmodus im optionalen Namespace-Feld benötigen noch eine gezielte Laufzeitprüfung.
- `OpcUaOutputSchemaTest` prüft Durchreichung, Präfix und Ablehnung von Feldnamenskonflikten.
- `opcua-dynamic-input-regression.ktr` zusammen mit den Linux- und Windows-Pan-Runnern prüft zwei unterschiedliche NodeIds/Namespace-URIs, durchgereichte Kontextfelder, typisierte Werte und Capture-ID.
- Der Linux-Pan-Lauf gegen den lokalen Simulator auf Port 4841 bestand am 2. Dezember 2026. Windows-Build/Pan und manuelle Dialogprüfung in Spoon bleiben für diesen Entwicklungsstand offen.
