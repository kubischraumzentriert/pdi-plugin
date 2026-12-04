# ADR-008: OPC-UA-Server-Step für PDI

- Status: Proposed
- Datum: 2026-12-03

## Kontext

Das PDI-Repository enthält bereits OPC-UA-Client-Steps für Lesen und Schreiben. Ein weiterer Anwendungsfall ist, ausgewählte, durch PDI normalisierte Werte als OPC-UA-Server für ein übergeordnetes System bereitzustellen. Ein Server lebt während der Transformation; ein gewöhnlicher endlicher Step-Abschluss darf den Server daher nicht versehentlich beenden.

## Vorgeschlagene Entscheidung

- Den Server als weiteren Step im bestehenden `pdi-opcua-plugin` anbieten und Servercode klar von den Client-Steps trennen. Das hält Read, Write und Server gemeinsam installierbar und nutzt eine gemeinsame Milo-Version; Server-Lebenszyklus und Sicherheitskonfiguration bleiben eigene Komponenten.
- Einen Sink-Step `OPC UA Server` anbieten. Eine Konfigurationstabelle deklariert die Variablen explizit mit stabiler NodeId/Namespace-URI, Datentyp und Startwert. Eingangszeilen dürfen nur Werte bestehender Konfigurationseinträge aktualisieren; sie legen keine beliebigen neuen Nodes an.
- Der Step startet den OPC-UA-Server während der Transformation. Nach dem Ende der Eingangszeilen hält er den Server bis zum Transformationsstopp aktiv und beendet ihn sauber beim Stoppen oder bei einem fatalen Fehler.
- Externe Clients erhalten zunächst nur Lesezugriff auf die deklarierten Variablen. Knotenwerte sollen Quellzeit und OPC-UA-Status transportieren, damit ein alter Wert nicht still wie ein aktueller erscheint.
- Bei der Entwicklung an PDI 9.4/Java 11 zunächst die bestehende Milo-Linie `0.6.16` verwenden; eine Milo-1.x-Migration wäre wegen des Java-17-Ziels ein separates Vorhaben.

## Noch offene Entscheidungen

- Welche Server-Security-Policies und Modi der erste UI-Dialog anbietet.
- Wie Serverzertifikat, private Schlüssel, Client-Trustlist und Benutzerkonten erstellt und geschützt werden.
- Ob Konfigurationswerte nur statische Startwerte sind oder im ersten nutzbaren Schnitt auch über zugeordnete Eingangszeilen aktualisiert werden. Der aktuelle Vorschlag unterstützt beides.
- Wie das Plugin-ZIP, Installationsskripte und gemeinsame vs. getrennte Versionsnummern organisiert werden.

## Betrachtete Alternativen

- Ein separates Server-Plugin/Maven-Modul: stärkere Abhängigkeits- und Release-Isolation, aber zusätzliche Installations- und Versionspflege für Anwender.
- Eingangszeilen dürfen beliebige NodeIds erzeugen: verworfen, weil Schreibdaten dann unkontrolliert den veröffentlichten Adressraum verändern könnten.
- Den Server beim Eingangsende stoppen: verworfen, weil eine Transformation mit endlichem Datenstrom den Server unmittelbar wieder abschalten würde.

## Konsequenzen

Der Server ist an die Lebensdauer einer laufenden PDI-Transformation gebunden. Ein dauerhaft betriebener Server benötigt daher einen kontrollierten, dokumentierten PDI-Lauf und eine saubere Stop-Strategie. Sichere Endpoints und dauerhafte Schlüsselverwaltung sind Teil des Designs; ein anonymer `None`-Endpoint darf nicht still als Produktionskonfiguration erscheinen.

## Verteidigung und Evidence

Der JUnit-Runtime-Test startet einen Milo-Server und prüft Browse unter `Objects → PDI`, Startwert, Aktualisierung und den Shutdown-Aufruf. Der Pan-Regressionslauf lädt den Step aus einer versionierten KTR und ordnet drei Zeilen anhand des Felds `node_id` zwei Quell-NodeIds zu. Ein externer Client bestätigt Browse sowie die getrennten Endwerte `Temperature=22` und `Pressure=101`. Damit ist eine Regression abgesichert, bei der ein einzelner letzter Wert irrtümlich alle Variablen überschreiben könnte. Noch offen sind Quellzeit/Status, Transformation-Stop/Portkonflikt als Regression, die manuelle Spoon-Prüfung der neuen Zuordnung und Windows-Build-/Laufzeitprüfung. Daher bleibt die ADR **Proposed** und der Serverstep-MVP auf Testbetrieb begrenzt.
