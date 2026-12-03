# ADR-006: Optionales Sammel-Lesen

- Status: Accepted
- Datum: 2026-12-03

## Kontext

Der OPC-UA-Read-Step liest im normalen Modus jede ausgewählte NodeId separat. Bei langen Node-Listen verursacht das mehrere OPC-UA-Serviceaufrufe je Durchlauf. Trigger-Snapshots lesen bereits alle Datenknoten gemeinsam.

## Entscheidung

Der Read-Step erhält eine Checkbox für Sammel-Lesen. Wenn aktiviert, liest der Step alle aufgelösten NodeIds mit einem OPC-UA Read-Serviceaufruf pro normalem Lese- oder Polling-Durchlauf. Ergebniswerte werden weiterhin in ursprünglicher NodeId-Reihenfolge als einzelne PDI-Zeilen mit dem bestehenden Ausgabeschema ausgegeben.

Die Checkbox ist standardmäßig aus, damit vorhandene Transformationen ihr bisheriges Laufzeitverhalten behalten. Im Trigger-Modus ist sie deaktiviert, da Trigger-Snapshots bereits einen gemeinsamen Read-Aufruf verwenden.

## Betrachtete Alternativen

- Sammel-Lesen immer aktivieren: verworfen, weil vorhandene Transformationen ihr Verhalten nicht still ändern sollen und Server bei großen Listen Obergrenzen für `MaxNodesPerRead` haben können.
- Alle Werte in eine einzige PDI-Zeile ausgeben: verworfen, weil sich dadurch das bisherige Zeilenschema ändern würde.
- Trigger-Snapshot zusätzlich von der Checkbox abhängig machen: verworfen, da die Subscription-Snapshot-Lesung bereits zusammengefasst ist.

## Konsequenzen

- Ein Sammelaufruf reduziert OPC-UA-Serviceaufrufe, hält aber das bestehende PDI-Ausgabeformat und die Reihenfolge bei.
- Serverlimits für die Zahl der Nodes je Read-Service können sehr lange Listen begrenzen; bei Bedarf sind begrenzte Teilpakete eine spätere Erweiterung.
- Pro Step bleibt die OPC-UA-Verbindung separat; PDI-Variablen teilen Konfigurationswerte, aber keine Milo-Session.

## Verteidigung und Evidence

- Die Linux-Pan-Regression für dynamische NodeIds aktiviert Sammel-Lesen und prüft das Laufzeit-Log, die erwartete Zeilenzahl und Reihenfolge. Die Windows-Fixture und der Runner enthalten dieselbe Prüfung; der Windows-Pan-Lauf steht noch aus, weil die lokale Plugin-Installation an einer Dateisperre scheiterte.
- Die Windows- und Linux-Maven-Suiten liefen jeweils mit 25 Tests ohne Fehler; zwei optionale Milo-Live-Tests wurden im Standardlauf übersprungen.
- Build-Erfolg belegt keine Laufzeitkompatibilität mit jedem Serverlimit. Große Listen und dokumentierte `MaxNodesPerRead`-Grenzen bleiben eine offene Prüfung.
