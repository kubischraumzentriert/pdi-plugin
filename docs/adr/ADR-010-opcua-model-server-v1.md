# ADR-010: OPC UA Model Server V1 mit lokalem NodeSet2

- Status: Proposed
- Datum: 2026-12-09

## Kontext

Der flache OPC UA Server stellt manuell definierte Variablen bereit. Für Gateways, die Daten in einer Anlagen- oder Companion-Spezifikationsstruktur veröffentlichen, muss der Modellbaum bereits vor der ersten PDI-Eingabe existieren und die Laufzeitdaten müssen gezielt einzelne Modellvariablen aktualisieren. Ein stilles Verflachen oder Ersetzen unbekannter NodeSet-Konstrukte könnte die Bedeutung des Informationsmodells verändern.

## Entscheidung

V1 ist ein eigener PDI-Step, der den vorhandenen Serverkern für Start, Stop und Sicherheit verwendet und ein lokales NodeSet2 vor dem Eingang der ersten Zeile lädt. Der Importer begrenzt und validiert die unterstützten Konstrukte. Er lädt keine Abhängigkeiten über das Netzwerk und bricht bei fehlenden lokalen Abhängigkeiten, nicht unterstützten Konstrukten oder ungültigen Zuordnungen mit einem verständlichen Fehler ab.

Bindings identifizieren die Eingangsquelle durch `source_id` und `source_node_id`, wählen ein PDI-Wertefeld und referenzieren das Ziel mit Namespace-URI plus typisierter NodeId. Eine Zeile aktualisiert genau ein gebundenes Ziel; leere Eingangswerte sind kein Schreibauftrag. Nicht initialisierte Live-Variablen haben keinen fingierten Good-Wert. V1 bildet aktuelle Werte ab und beansprucht keine vollständige Machinery- oder andere Companion-Spec-Konformität.

## Betrachtete Alternativen

- Den flachen Server-Step um beliebige Modellimportoptionen erweitern: verworfen, weil ein eigener Step einen klaren, begrenzten Modellvertrag und eigenen Dialog bietet, während bestehende KTRs unverändert bleiben.
- Unbekannte Nodes, Referenzen oder Werte stillschweigend verflachen/überspringen: verworfen, weil das Ergebnis dann nicht mehr zuverlässig dem gelieferten Informationsmodell entspricht.
- Modellabhängigkeiten zur Laufzeit aus dem Netz laden: verworfen, weil Serverstarts reproduzierbar und offline nachvollziehbar sein sollen.
- Vollständige NodeSet2-/Companion-Spec-Unterstützung behaupten: nicht Bestandteil dieser V1; die Runtime importiert nur eine dokumentierte Teilmenge.

## Konsequenzen

- NodeSet-Dateien und Abhängigkeiten müssen lokal versioniert beziehungsweise bereitgestellt und vor Veröffentlichung geprüft werden.
- Der Parser muss bei nicht unterstützten Konstrukten fail-fast arbeiten; Tests prüfen XML-Härtung, Pflichtknoten, Typen, Abhängigkeitsversionen und Namespace-URI-Auflösung.
- Produktiv verwendete Vertragsfelder, Datentypen und Einheiten bleiben an externe Vertragsfassungen gebunden. Unbestätigte Typ-/Einheitenannahmen und fehlender Teilebezug müssen sichtbar dokumentiert werden.
- Eine gemeinsame Modellstruktur oder OPC-UA-Session über mehrere Transformationsläufe ist nicht Teil dieser Entscheidung.

## Verteidigung und Evidence

Die Java-11-Maven-Suite und die gezielten Milo-Runtime-Tests decken den begrenzten Import, Waiting-Status, statische Werte, gezielte Zielaktualisierung und Namespace-URI-Auflösung ab. Der Pan-Nachweis bestätigt das gebaute Plugin-ZIP in einer isolierten Linux-PDI-Laufzeit mit einem unabhängigen asyncua-Client für das synthetische Modell. Das belegt keine Spoon-Dialogfunktion, Windows-Unterstützung, vollständige Machinery-Konformität oder gestufte Pan-Freigabe jeder einzelnen Eingangszeile. Diese offenen Nachweise bleiben im Statusanker ausgewiesen.
