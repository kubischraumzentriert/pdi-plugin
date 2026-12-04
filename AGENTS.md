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

- Softwarequalität ist Teil jeder Implementierung: Änderungen sollen Clean-Code-Prinzipien befolgen (kleine, klar benannte Methoden, eindeutige Zuständigkeiten, verständliche Fehlertexte) und mit sinnvollen Unit- oder Regressionstests abgesichert werden. Tests nicht nur ergänzen, sondern tatsächlich ausführen; gefundene Fehler vor Abschluss korrigieren. Tests sollen relevante Risiken abdecken, nicht durch große Mengen oberflächlicher Assertions künstlich wachsen.
- Plugin- und Simulator-Code liegen im selben GitHub-Sammelrepository. Das PDI-Plugin ist unter `opc-ua-plugin/`, der OPC-UA-Testserver unter `opc-ua-server/`.
- Java-Quellcode und Plugin-ZIP bleiben plattformneutral. Für Windows und Linux gibt es eigene Build-/Installationsskripte, die gegen die passende lokale PDI-Installation und deren SWT-JAR bauen. Das gemeinsame ZIP ist als Paketierungsentscheidung Accepted; die Laufzeitunterstützung beider Plattformen muss weiterhin separat nachgewiesen werden.
- `PDI_HOME` zeigt auf das `data-integration`-Verzeichnis. `PDI_JAVA_HOME` muss auf ein JDK 11 zeigen. Maven und PDI liegen außerhalb des Repositories; keine maschinenspezifischen Pfade als globale Voraussetzung festschreiben.
- Auf dieser Entwicklungsmaschine ist Maven 3.10.2 benutzerweit unter `~/.local/bin/mvn` verfügbar; Distribution: `~/.local/share/apache-maven/3.10.2`. Zu Beginn `command -v mvn` und `mvn -version` prüfen. Der globale Maven-Aufruf verwendet möglicherweise ein anderes Java als PDI: Für PDI-Builds weiter explizit JDK 11 über `PDI_JAVA_HOME`/`JAVA_HOME` setzen und die globale Java-Auswahl nicht ändern.
- Vor plattform- oder rechnergebundenen Builds prüfen, ob außerhalb des Repositories ein lokales Rechnerprofil unter `../work/machine-profiles/` vorliegt. Das optionale Profil kann bekannte Pfade und verfügbare lokale Testdienste festhalten; es bleibt lokal, wird nicht committet und ersetzt nicht die Prüfung, ob der jeweilige Dienst gerade erreichbar ist.
- Keine Passwörter, privaten Zertifikate, PDI-Runtime-Dateien, lokalen KTRs, Build-Ausgaben oder Maven-Caches einchecken.
- Tests verwenden ausschließlich versionierte KTR-Fixtures unter `src/test/resources/pdi/` und eindeutige temporäre Ausgabeordner; nutzereigene Transformationen dürfen dabei nicht geladen oder überschrieben werden. Vor einer beabsichtigten Änderung und Speicherung einer nutzereigenen `.ktr` zuerst eine datierte Sicherung unter `../work/transformation-backups/` erstellen und prüfen, dass die Kopie bytegenau ist. Reines Prüfen oder Ausführen ohne Änderung und Speicherung erfordert keine Sicherung.
- Vor einer angekündigten manuellen Spoon-Prüfung die benötigten OPC-UA-Simulatoren prüfen und starten, falls sie nicht laufen und ihre Ports frei sind. Den aktiven Endpoint mitteilen; laufende Server nicht unbeabsichtigt ersetzen oder beenden. Der lokale anonyme Simulator nutzt üblicherweise `opc.tcp://127.0.0.1:4841/wii/`; sichere oder Podman-Profile nur starten, wenn sie für den Test benötigt werden.
- Vor Commit oder Push `gitleaks git . --redact=100` für die Git-Historie und `gitleaks dir . --config .gitleaks.toml --redact=100` für den aktuellen Repository-Inhalt ausführen. Gitleaks-Fundstellen nicht mit unredigierten Secret-Werten in Chat, Logs oder PR-Beschreibungen kopieren; Findings anhand von Regel, Datei und Zeile prüfen.
- Gitleaks zentral und projektübergreifend verwenden: zuerst `command -v gitleaks` und `gitleaks version` prüfen. Auf dieser Entwicklungsmaschine liegt es unter `~/.local/bin/gitleaks`. Nicht in ein Repo- oder Workspace-Unterverzeichnis installieren; falls die zentrale Installation fehlt und ohne Schreibrechte nicht möglich ist, den passenden `sudo install`-Befehl nennen.
- Vor einem ausdrücklich beauftragten Push die GitHub-Authentifizierung früh prüfen (`gh auth status` oder `git push --dry-run origin <branch>`), bevor der finale Commit erstellt wird. Bei fehlender Git-CLI-Authentifizierung eine verbundene GitHub-Integration bevorzugen, die den kompletten geprüften Commit überträgt und den lokalen Branch danach abgleichen lässt; keine große Folge einzelner Datei-Commits erzeugen. Eine Auto-Review-Ablehnung nicht über einen anderen Übertragungsweg umgehen. Bei einem fest codierten Passwort in Tests stattdessen einen zur Laufzeit zufällig erzeugten, nur im Test verwendeten Wert einsetzen und die Tests erneut ausführen.
- Keine festen Passwortwerte in Tests oder Test-Fixtures ablegen, auch wenn sie als temporär oder nur für Unit-Tests bezeichnet sind. Wo Authentifizierung im Test nötig ist, eine flüchtige Laufzeit-Zufallszeichenfolge verwenden und weder die Zeichenfolge noch echte Zugangsdaten protokollieren.
- Erfolgsmeldungen müssen die tatsächlich gelaufene Prüfung nennen. Spoon-Start allein belegt nicht, dass das Plugin geladen oder ausgeführt wurde. Übersprungene oder nicht verfügbare Prüfungen ausdrücklich kennzeichnen.
- Relevante Projektstände, offene Punkte und Belege nach größeren Änderungen in Statusanker und/oder Fahrplan nachziehen. ADRs begründen Entscheidungen; das Verteidigungsregister dokumentiert, wodurch wichtige Entscheidungen überprüfbar sind.

## Versionierung

- Vor jeder Versionsänderung Zielversion und Grund mit dem Nutzer besprechen. POM, `version.xml`, Step-Beschreibungen, Changelog, Tests und Artefakt erst nach bestätigter Versionswahl gemeinsam aktualisieren.
- `opc-ua-plugin/pom.xml` ist die Quelle der Plugin-Version; `opc-ua-plugin/src/main/resources/version.xml` muss dieselbe Version enthalten. ZIP-Dateinamen werden aus der POM abgeleitet.
- Während der Entwicklung nach `0.x.y` erhöhen Fehlerkorrekturen die Patch-Version, kompatible Funktionen die Minor-Version und inkompatible Änderungen die Major-Version. Vor einem Release Snapshot-Suffix entfernen und Changelog, Tag und Release auf dieselbe Version abstimmen.
- Ein Snapshot-ZIP, das bereits zur Prüfung ausgegeben wurde, wird nicht unter derselben Versionsnummer ersetzt. Für den nächsten korrigierten Stand mindestens die Patch-Version erhöhen; Snapshots sind keine veröffentlichten Releases und erhalten keinen Release-Tag.
- Die ausführliche Versions- und Releasepflege steht in `docs/development/WORKFLOW.md`. Versionsänderungen in POM, `version.xml`, Changelog, Statusanker und Build-Artefakt müssen zusammenpassen.

## Branch- und PR-Regel

- Für Java-Code, Build-/Installationsskripte, Abhängigkeiten, Tests, CI und dauerhafte Architekturentscheidungen einen Feature-Branch und Pull Request gegen `main` verwenden. Für reine Dokumentänderungen ist derselbe Ablauf der Standard; eine kleine direkte Änderung an `main` nur auf ausdrückliche Anweisung.
- Branch-Namen beginnen mit `feat/`, `fix/`, `build/`, `docs/` oder `chore/` und beschreiben den Scope knapp.
- Pull Requests enthalten Zweck, Umfang, betroffene Plattformen, ausgeführte Prüfungen mit Ergebnissen, offene Nachweise und bei Bedarf ADR-/Registerverweise. Für Windows und Linux den Build und den Spoon-Lauf getrennt ausweisen.
- Commit, Push, PR-Erstellung, Ready-for-review-Markierung und Merge nur ausführen, wenn der Nutzer die jeweilige externe Git-Aktion ausdrücklich beauftragt hat. Lokale Implementierung und lokale Branches sind davon getrennt.
- Nie fremde Änderungen zurücksetzen oder überschreiben. Vor Git-Änderungen `git status --short --branch` prüfen.

Die verbindlichen Details stehen in `docs/development/WORKFLOW.md` und der PR-Vorlage unter `.github/PULL_REQUEST_TEMPLATE.md`.
