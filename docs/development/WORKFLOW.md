# Entwicklungs- und PR-Ablauf

## Zweck und führende Dateien

`AGENTS.md` ist der automatische Einstieg für Coding-Agents. Dieser Leitfaden legt den gemeinsamen Entwicklungsablauf fest. Der aktuelle Stand und bestätigte Prüfungen stehen in `opc-ua-plugin/statusanker.md`; dauerhafte technische Entscheidungen stehen in ADRs; das Verteidigungsregister hält Prüfung und Evidenzgrenzen fest. Der Fahrplan enthält offene und spätere Arbeiten.

Vor einer Änderung die konkret betroffene Datei lesen. Bei technischen Änderungen außerdem nach vorhandenen Implementierungen, offenen Punkten und einschlägigen ADRs suchen. Dokumente, Tests und Statusangaben müssen mit dem ausführbaren Code übereinstimmen.

## Branch und Umfang

1. `git status --short --branch` ausführen und ungeklärte Änderungen erhalten.
2. Arbeit in einen klaren, überprüfbaren Slice mit sichtbarem Ziel teilen.
3. Für Implementierung, Build-/Installationsskripte, Tests, Abhängigkeiten, CI oder Architekturänderungen einen Branch von `main` anlegen. Branch-Namen: `feat/<thema>`, `fix/<thema>`, `build/<thema>`, `docs/<thema>` oder `chore/<thema>`.
4. `main` nicht für laufende technische Änderungen verwenden. Reine kleine Doku-Korrekturen dürfen nur dann direkt auf `main`, wenn der Nutzer das ausdrücklich verlangt.

Der Standard ist ein Pull Request nach `main`. Kleine PRs mit einem klaren Zweck sind leichter zu prüfen als Sammel-PRs.

## Implementierung und Plattformen

- Eine Änderung erhält ein gemeinsames Java-Plugin und ein gemeinsames Plugin-ZIP. Die OS-spezifischen Unterschiede liegen in `build.ps1`/`install-local.ps1` und `build.sh`/`install-local.sh`.
- Windows-Builds verwenden das SWT-JAR aus `PDI_HOME/libswt/win64/`; Linux-Builds verwenden das SWT-JAR aus `PDI_HOME/libswt/linux/x86_64/`. PDI- und SWT-Klassen bleiben `provided` und werden nicht in das Plugin-ZIP gepackt.
- `PDI_HOME` muss direkt auf `data-integration` zeigen. `PDI_JAVA_HOME` muss ein JDK 11 bezeichnen. `MAVEN_BIN` und `PDI_MAVEN_REPO` dürfen pro Rechner gesetzt werden. Keine fest verdrahteten Rechnerpfade oder globalen Java-Änderungen voraussetzen.
- Alte Plugin-Dateien bei lokaler Installation sichern, bevor eine neue Version eingesetzt wird. Spoon vor der Installation vollständig schließen und danach neu starten.

### Versionierung

- `opc-ua-plugin/pom.xml` ist die Quelle der Plugin-Version; `src/main/resources/version.xml` muss dieselbe Version enthalten. Build- und Installationsskripte leiten den ZIP-Namen aus der POM ab.
- Während der Entwicklung nach `0.x.y` wird der nächste veröffentlichbare Patch als `0.x.(y+1)-SNAPSHOT` geführt. Bugfixes erhöhen die Patch-Version, kompatible Funktionen die Minor-Version und inkompatible Änderungen die Major-Version.
- Vor einem Release Snapshot-Suffix entfernen, `CHANGELOG.md` aktualisieren und Tag sowie Release mit derselben Version versehen. Bereits veröffentlichte Versionen nicht nachträglich überschreiben.

### Nachweis für Plattform-Support

Support für ein Betriebssystem wird erst als bestätigt dokumentiert, wenn für das jeweilige PDI-Paket mindestens Folgendes nachgewiesen ist:

1. Build erfolgreich mit der installierten PDI-Version und JDK 11.
2. Plugin-ZIP in eine PDI-Installation dieses Betriebssystems installiert.
3. Spoon lädt den Step und öffnet seinen Dialog.
4. Die JUnit-Unit-/Regressionstests laufen im Maven-Build auf Windows und Linux.
5. Ein begrenzter OPC-UA-Testlauf liest eine bekannte Node und liefert erwartete Felder/Status. Die versionierten KTR-Fixtures dafür werden mit der Plattform-Runnerdatei `test-pan-regression.ps1`/`pan.bat` unter Windows oder `test-pan-regression.sh`/`pan.sh` unter Linux ausgeführt.

Build, Plugin-Laden, Spoon-Dialog und Laufzeitprüfung sind getrennte Nachweise. Ein Erfolg auf Windows belegt keinen Linux-Support und umgekehrt. Bei nicht verfügbarer Testumgebung Ergebnis und offene Grenze statt einer Supportbehauptung dokumentieren.

Wird der Python-Testserver geändert, sind der Unit-Testlauf mit `uv run python -m unittest discover -s tests` und ein Start-/Stop-Nachweis des Simulators die erwarteten Prüfpunkte für die betroffene Plattform. Bei Änderungen an Authentifizierung oder Zertifikaten sind das sichere Profil und seine betriebssystemspezifischen Dateirechte gesondert zu prüfen. Nicht ausgeführte Prüfpunkte bleiben im PR als offen markiert.

Die PDI-Testtransformationen und Testdaten gehören versioniert ins Repository. Pan-Runner müssen denselben KTR-Satz verwenden und einen Endpoint aus `OPCUA_TEST_ENDPOINT` übernehmen, damit lokale oder WSL-erreichbare Simulatoren ohne Änderung der Fixtures getestet werden können. Der unbegrenzte Capture-Fall wird vom Runner nach geprüftem Start kontrolliert beendet.

Nutzereigene Transformationen sind Arbeitsdaten und keine Test-Fixtures. Tests laden ausschließlich versionierte Fixture-Dateien und schreiben Ergebnisse in eindeutige temporäre Ordner. Eine Sicherung der Nutzerdatei ist erforderlich, bevor sie beabsichtigt geändert und gespeichert wird; für reines Prüfen oder Ausführen ohne Änderung und Speicherung ist keine Sicherung nötig. Änderungen an einer Nutzertransformation werden nach Möglichkeit an einer Arbeitskopie vorgenommen.

## Prüfung und Dokumentation

- Vor dem PR die zum Slice passenden statischen Prüfungen, Builds und Tests ausführen, sofern verfügbar und beauftragt. Dokumentiere konkrete Befehle, Plattform/Version, Ergebnis und nicht ausgeführte Prüfschritte.
- Keine erfolgreiche Prüfung aus einer älteren Installation als Beleg für neue Änderungen ausgeben.
- Für eine Änderung an Architektur, Sicherheitsgrenze, Plattformkompatibilität, Laufzeitverhalten oder Paketformat prüfen, ob ein ADR erforderlich ist. Routineänderungen brauchen kein ADR.
- Im selben Slice den Statusanker, Fahrplan, ADR-Status und Verteidigungsregister nachführen, wenn sich bestätigte Fakten, offene Punkte oder Verteidigungsevidence ändern. Nicht betroffene Register bewusst unverändert lassen.
- Keine Geheimnisse, Zertifikate, privaten Schlüssel, lokale Transformationen, PDI-Installationen oder generierte Pakete einchecken.

## Commit und Pull Request

Commit-Titel sind kurz und beschreiben die Änderung als Handlung. Der Commit-Text nennt Motivation, wesentliche Änderung und das tatsächliche Prüfergebnis. Beispiel:

```text
Add Windows build and install scripts

Build the plugin against the SWT API shipped with the local Windows PDI
installation. Keep the ZIP platform-neutral. Windows Spoon execution remains
unverified until a local OPC-UA run is recorded.
```

Jeder PR beantwortet:

- Warum ist die Änderung nötig und was gehört ausdrücklich zum Scope?
- Welche Module, Dateien und Plattformen sind betroffen?
- Welche Build-, Test- und manuellen Spoon-Prüfungen liefen tatsächlich?
- Welche Nachweise fehlen noch, und was blockiert eine Supportaussage?
- Welche ADRs oder Registereinträge werden ergänzt oder bewusst nicht geändert?

Bei Änderungen mit unvollständiger Plattformprüfung bleibt der PR als Draft kenntlich. Ready-for-review und Merge erst nach inhaltlicher Prüfung und vorhandenen Pflichtnachweisen. Die GitHub-Aktion selbst braucht einen ausdrücklichen Auftrag des Nutzers.

## Pull-Request-Prüfung

Prüfer vergleichen Scope und Diff mit dem Ziel, achten auf unbeabsichtigte Änderung an der jeweils anderen Plattform, prüfen Fehler- und Abbruchpfade, Geheimnisse und Dokumentation und vergleichen Evidence mit den Supportbehauptungen. Eine grüne CI ersetzt keine manuelle Spoon-Prüfung, wenn SWT oder PDI-Laufzeitverhalten geändert wurde.
