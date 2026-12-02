# Agentenanweisungen für pdi-plugin

Diese Datei ist der automatische Einstiegspunkt für Coding-Agents. Lies sie zu Beginn jeder Aufgabe zuerst. Sie enthält dauerhafte Arbeitsregeln; den aktuellen Projektstand hält der Statusanker.

## Pflichtlektüre

1. `AGENTS.md` (diese Datei)
2. `README.md`
3. `opc-ua-plugin/statusanker.md`
4. `docs/development/WORKFLOW.md`
5. Für größere oder statusbezogene Arbeiten zusätzlich `opc-ua-plugin/docs/roadmap.md`.

Vor jeder Änderung die betroffenen Dateien und ihre unmittelbaren Zusammenhänge lesen. Bei Build-/Plattformarbeiten außerdem `opc-ua-plugin/docs/install-from-github.md`, `docs/adr/README.md`, das passende ADR und das Verteidigungsregister lesen. Nicht aus historischen Notizen auf den aktuellen Stand schließen.

## Projektregeln

- Plugin- und Simulator-Code liegen im selben GitHub-Sammelrepository. Das PDI-Plugin ist unter `opc-ua-plugin/`, der OPC-UA-Testserver unter `opc-ua-server/`.
- Java-Quellcode und Plugin-ZIP bleiben plattformneutral. Für Windows und Linux gibt es eigene Build-/Installationsskripte, die gegen die passende lokale PDI-Installation und deren SWT-JAR bauen. Das gemeinsame ZIP ist als Paketierungsentscheidung Accepted; die Laufzeitunterstützung beider Plattformen muss weiterhin separat nachgewiesen werden.
- `PDI_HOME` zeigt auf das `data-integration`-Verzeichnis. `PDI_JAVA_HOME` muss auf ein JDK 11 zeigen. Maven und PDI liegen außerhalb des Repositories; keine maschinenspezifischen Pfade als globale Voraussetzung festschreiben.
- Keine Passwörter, privaten Zertifikate, PDI-Runtime-Dateien, lokalen KTRs, Build-Ausgaben oder Maven-Caches einchecken.
- Vor Commit oder Push `gitleaks git . --redact=100` für die Git-Historie und `gitleaks dir . --config .gitleaks.toml --redact=100` für den aktuellen Repository-Inhalt ausführen. Gitleaks-Fundstellen nicht mit unredigierten Secret-Werten in Chat, Logs oder PR-Beschreibungen kopieren; Findings anhand von Regel, Datei und Zeile prüfen.
- Erfolgsmeldungen müssen die tatsächlich gelaufene Prüfung nennen. Spoon-Start allein belegt nicht, dass das Plugin geladen oder ausgeführt wurde. Übersprungene oder nicht verfügbare Prüfungen ausdrücklich kennzeichnen.
- Relevante Projektstände, offene Punkte und Belege nach größeren Änderungen in Statusanker und/oder Fahrplan nachziehen. ADRs begründen Entscheidungen; das Verteidigungsregister dokumentiert, wodurch wichtige Entscheidungen überprüfbar sind.

## Branch- und PR-Regel

- Für Java-Code, Build-/Installationsskripte, Abhängigkeiten, Tests, CI und dauerhafte Architekturentscheidungen einen Feature-Branch und Pull Request gegen `main` verwenden. Für reine Dokumentänderungen ist derselbe Ablauf der Standard; eine kleine direkte Änderung an `main` nur auf ausdrückliche Anweisung.
- Branch-Namen beginnen mit `feat/`, `fix/`, `build/`, `docs/` oder `chore/` und beschreiben den Scope knapp.
- Pull Requests enthalten Zweck, Umfang, betroffene Plattformen, ausgeführte Prüfungen mit Ergebnissen, offene Nachweise und bei Bedarf ADR-/Registerverweise. Für Windows und Linux den Build und den Spoon-Lauf getrennt ausweisen.
- Commit, Push, PR-Erstellung, Ready-for-review-Markierung und Merge nur ausführen, wenn der Nutzer die jeweilige externe Git-Aktion ausdrücklich beauftragt hat. Lokale Implementierung und lokale Branches sind davon getrennt.
- Nie fremde Änderungen zurücksetzen oder überschreiben. Vor Git-Änderungen `git status --short --branch` prüfen.

Die verbindlichen Details stehen in `docs/development/WORKFLOW.md` und der PR-Vorlage unter `.github/PULL_REQUEST_TEMPLATE.md`.
