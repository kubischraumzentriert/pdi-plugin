# Architekturentscheidungen – Verteidigungsregister

Dieses Register ergänzt ADRs. Es beantwortet für ausgewählte langlebige Entscheidungen: wodurch wird eine Verletzung sichtbar, welche Evidence liegt tatsächlich vor und welche Grenze bleibt offen? Die ADR bleibt die Quelle für Kontext und Entscheidung; dieses Register ist kein Ersatz dafür.

Die Pflege ist bewusst leichtgewichtig: nur Entscheidungen mit Plattform-, Paketierungs-, Security- oder Laufzeitwirkung aufnehmen. Eine Entscheidung darf als Proposed geführt werden. Lokale Evidence belegt nur den konkreten Lauf und die dokumentierte Umgebung.

## Register

| Entscheidung | Geltungsbereich | Verteidigung / Prüfung | Tatsächliche Evidence und Grenze | Stand / nächster Nachweis |
|---|---|---|---|---|
| [ADR-001](../adr/ADR-001-gemeinsames-plugin-fuer-windows-und-linux.md): gemeinsames Plugin-ZIP mit OS-spezifischen Build-Skripten | PDI CE 9.4.0.0-343, Java 11, Windows und Linux | Pro Zielsystem den passenden SWT-Compile-Pfad verwenden; Build, Plugin-Laden, Spoon-Dialog und begrenzten OPC-UA-Lauf separat dokumentieren. `src/assembly/plugin.xml` darf keine SWT-Nativdateien bündeln. | Linux-Build und frühere Spoon-MVP-/Browse-/Preview-Läufe sind im `opc-ua-plugin/statusanker.md` beschrieben. Windows: Build gegen lokale PDI-/SWT-API erfolgreich (`BUILD SUCCESS`, Tests übersprungen); Nutzer bestätigt eine Transformation, die OPC-UA-Daten empfing und in JSON schrieb. Details zu NodeIds und Statuswerten wurden nicht berichtet. | **Entscheidung Accepted; Windows-Ende-zu-Ende-Ausführung belegt.** Linux-Build und -Lauf mit den neuen Skripten stehen aus. |
| [ADR-002](../adr/ADR-002-podman-simulator-unter-wsl.md): Podman-Simulator unter WSL mit anonymem Lesezugriff | Lokaler OPC-UA-Testserver, Windows PDI und Ubuntu/WSL | Container bindet Port 4841; anonyme Rolle darf Browse/Read, aber nicht Write/Call. WSL-IP vor Spoon-Verbindung neu abfragen; NoSecurity nicht öffentlich weiterleiten. | Podman 4.9.3 Image gebaut und Container gestartet. asyncua 1.1.8-Client im Container las Namespace-Index 2 und `Sequence=189`; ein isolierter Windows-Client las `Sequence=1928`. Nutzer bestätigte Zugriff aus Spoon und erfolgreiche JSON-Ausgabe einer Windows-Transformation. | **Vorgeschlagene Entscheidung; Windows-OPC-UA-Ende-zu-Ende-Read belegt.** Linux-Nachweis und Bestätigung des ADR-Status stehen aus. |

## Pflegehinweis

Bei einer wesentlichen Änderung an Plattformstrategie, Paketinhalt, PDI-/Java-Zielversion oder Security-Verhalten Registereintrag gegen ADR, Implementierung, Tests und Statusanker abgleichen. Eine Supportbehauptung nicht allein aus einer erfolgreichen Kompilierung ableiten.
