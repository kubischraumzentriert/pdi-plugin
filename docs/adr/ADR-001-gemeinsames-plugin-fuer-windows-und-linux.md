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

Vorhandene Evidence: Linux-Build und frühere lokale Spoon-Prüfungen sind im Statusanker beschrieben. Am 1. Dezember 2026 wurde das gemeinsame ZIP unter Windows gegen die installierte PDI-9.4.0.0-343- und Windows-SWT-API mit Temurin 11.0.33.1 erfolgreich gebaut (`BUILD SUCCESS`, Tests übersprungen). Der Nutzer hat anschließend eine Windows-Transformation mit dem Plugin ausgeführt: OPC-UA-Daten wurden empfangen und in eine JSON-Datei geschrieben. Das bestätigt einen Windows-Ende-zu-Ende-Lauf; konkrete NodeIds, Statuswerte und Transformationsparameter wurden in der Rückmeldung nicht festgehalten. Ein Linux-Build und -Lauf nach den neuen Skripten stehen weiterhin aus.

## Offene Punkte

- Den Linux-Build und einen begrenzten OPC-UA-Lauf mit den Linux-Skripten nachvollziehen.
- Das erzeugte ZIP in Spoon gegen den lokalen Simulator ausführen.
- Den aktuellen Bash-Build und den Laufzeitpfad auf Linux nach Einführung der neuen Governance erneut nachvollziehen.
- Nach beiden Ergebnissen prüfen, ob der gemeinsame Paketinhalt die Laufzeitunterschiede abdeckt oder ob ein konkreter Grund für getrennte Artefakte besteht.
