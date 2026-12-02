# ADR-001: Gemeinsames Plugin mit OS-spezifischen Build-Skripten

- Status: Accepted
- Datum: 2026-12-01

## Kontext

Das Repository enthält ein Java-PDI-Plugin und einen OPC-UA-Testserver. PDI CE 9.4 wird unter Windows und Linux eingesetzt. Der vorhandene Build verwendet Bash und extrahiert die SWT-Compile-Klassen aus `libswt/linux/x86_64/swt.jar`; eine Windows-PDI-Installation liefert das entsprechende JAR unter `libswt/win64/swt.jar`.

Das Plugin-ZIP enthält das Plugin-JAR, Ressourcen und Java-Laufzeitabhängigkeiten. SWT ist eine PDI-`provided`-Abhängigkeit und gehört nicht in das ZIP. Ob PDI/SWT-Laufzeitunterschiede weitere Paketvarianten erfordern, muss durch Tests auf beiden Betriebssystemen geklärt werden.

## Entscheidung

Dieselbe Java-Codebasis und dasselbe Plugin-ZIP für Windows und Linux verwenden. Die Build- und Installationsschritte bleiben betriebssystemspezifisch:

- Linux: Bash (`build.sh`, `install-local.sh`) mit dem Linux-SWT-JAR.
- Windows: PowerShell (`build.ps1`, `install-local.ps1`) mit dem Windows-SWT-JAR.

Beide Builds zielen auf PDI CE 9.4.0.0-343 und Java 11. Die Maven-Caches sind je Betriebssystem getrennt, weil sie das jeweilige lokale SWT-Compile-JAR enthalten. Eine eigene plattformspezifische ZIP-Variante wird erst eingeführt, wenn ein konkreter Laufzeit- oder Paketierungsunterschied das verlangt. Der Nutzer hat diese Paketierungsentscheidung am 2026-12-01 bestätigt.

## Betrachtete Alternativen

- Zwei getrennte Plugin-Codebasen: verworfen, weil Verhalten und Fixes unnötig auseinanderlaufen würden.
- Unterschiedliche Plugin-ZIPs ohne nachgewiesenen nativen Inhalt: vorerst nicht gewählt; das Assembly packt SWT nicht ein.
- Nur Maven-Aufruf ohne Betriebssystemskripte: verworfen, weil die PDI- und SWT-Compile-Abhängigkeiten aus der vorhandenen PDI-Installation stammen.

## Konsequenzen

- Eine fachliche Änderung wird nur einmal in Java umgesetzt; Build und Installation werden je Plattform reproduzierbar aufrufbar.
- Der Build muss Java 11 und passende JARs aus `PDI_HOME` verwenden, nicht das zufällige System-Java.
- Die Entscheidung für ein gemeinsames ZIP legt das Paketformat fest, sie bestätigt keine Laufzeitfreigabe. Windows- und Linux-Support darf erst nach Build, Installation, Step-Dialog und einem begrenzten OPC-UA-Lauf je Zielsystem behauptet werden.
- Ändert sich die PDI-Version, muss die Kompatibilität der SWT-Compile-API erneut geprüft werden.

## Verteidigung und Evidence

Der Build soll das SWT-JAR passend zum Host-PDI auswählen und PDI-Klassen als `provided` halten. Der PR-Prüfplan dokumentiert Windows und Linux getrennt. Das Verteidigungsregister erfasst tatsächliche Evidence und offene Grenzen.

Vorhandene Evidence: Am 2. Dezember 2026 wurden Windows- und Linux-Build mit Temurin 11.0.33.1/Maven 3.10.2 gegen PDI 9.4.0.0-343 erfolgreich ausgeführt; jeweils sechs JUnit-Tests bestanden. Die zwei opt-in Milo-Live-Integrationstests bestanden auf beiden Plattformen gegen den anonymen Simulator. Jeweils fünf versionierte Pan-Szenarien bestanden: unter Windows mit `pan.bat`, unter Linux mit `pan.sh` und Linux-SWT in einer nativen WSL-Kopie derselben PDI-Version. Windows installierte Plugin-JAR entsprach bytegenau der Windows-Build-JAR. Frühere Windows-JSON-Transformation und Spoon-Browse-/Preview-Prüfungen sind ebenfalls im Statusanker dokumentiert. Die aktuellen Trigger-Register wurden noch nicht manuell in Spoon auf beiden Plattformen geöffnet und gespeichert; die Pan-Läufe bestätigen nur den headless Laufzeitpfad.

## Offene Punkte

- Das aktuelle Trigger-Register in Spoon auf Windows und Linux öffnen, speichern und wieder öffnen.
- Den gemeinsamen Paketinhalt über Windows- und Linux-Builds auf Unterschiede außerhalb von Build-Zeitstempeln prüfen.
- Nach beiden Ergebnissen prüfen, ob der gemeinsame Paketinhalt die Laufzeitunterschiede abdeckt oder ob ein konkreter Grund für getrennte Artefakte besteht.
