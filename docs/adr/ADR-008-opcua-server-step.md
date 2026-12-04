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

- Ob der einzelne Benutzeraccount für den ersten sicheren Server-Step ausreicht oder später mehrere Konten/Rollen benötigt werden.
- Wie Zertifikatsrotation und der Austausch von Client-Anwendungszertifikaten im Spoon-Dialog unterstützt werden sollen; aktuell erfolgt der Client-Trust über Dateien und Neustart.
- Ob Konfigurationswerte nur statische Startwerte sind oder im ersten nutzbaren Schnitt auch über zugeordnete Eingangszeilen aktualisiert werden. Der aktuelle Vorschlag unterstützt beides.
- Wie das Plugin-ZIP, Installationsskripte und gemeinsame vs. getrennte Versionsnummern organisiert werden.

## Betrachtete Alternativen

- Ein separates Server-Plugin/Maven-Modul: stärkere Abhängigkeits- und Release-Isolation, aber zusätzliche Installations- und Versionspflege für Anwender.
- Eingangszeilen dürfen beliebige NodeIds erzeugen: verworfen, weil Schreibdaten dann unkontrolliert den veröffentlichten Adressraum verändern könnten.
- Den Server beim Eingangsende stoppen: verworfen, weil eine Transformation mit endlichem Datenstrom den Server unmittelbar wieder abschalten würde.

## Konsequenzen

Der Server ist an die Lebensdauer einer laufenden PDI-Transformation gebunden. Ein dauerhaft betriebener Server benötigt daher einen kontrollierten, dokumentierten PDI-Lauf und eine saubere Stop-Strategie. Neue Steps starten mit `Basic256Sha256`/`SignAndEncrypt`, einem einzelnen Username/Password-Account und einem persistenten selbstsignierten Serverzertifikat unter `${KETTLE_HOME}/opcua-server` (Fallback `~/.pentaho/opcua-server`). Die private Schlüsseldatei wird auf POSIX-Systemen mit `0600` geschützt. Secure Starts ohne Zugangsdaten schlagen fehl. Als Passwortspeicher kann PDI-`Encrypted` oder eine PDI-Variable wie `${OPCUA_SERVER_PASSWORD}` verwendet werden; reale Geheimnisse werden nicht als Klartext in die KTR geschrieben. Der Client muss das Serverzertifikat vertrauen. Der Server akzeptiert nur Client-Anwendungszertifikate aus seiner Trustlist unter `trust-list/trusted/certs`; Trust-All auf der Client-Seite wirkt darauf nicht. Der angekündigte Host ist an das beim ersten Start generierte Zertifikat gebunden; ein abweichender Host wird mit verständlichem Fehler abgewiesen. `None` bleibt eine explizite lokale Testeinstellung und ist kein Fallback: anonym ist Standard, der Server-Step kann Username/Password optional aktivieren, wobei das Passwort ohne Transportverschlüsselung übertragen wird. Diese Option ist nur für Loopback oder anderweitig verschlüsselte, vertrauenswürdige VPNs vorgesehen. Ein eigener anonymer `/discovery`-Endpoint ermöglicht nur die Endpoint-Ermittlung; Variablenzugriff erfordert den sicheren Endpoint und Benutzeranmeldung.

## Verteidigung und Evidence

Der JUnit-Runtime-Test startet einen Milo-Server und prüft Browse unter `Objects → PDI`, Startwert, Aktualisierung und den Shutdown-Aufruf. Eine zusätzliche sichere Milo-Regression mit zufällig erzeugten Zugangsdaten prüft Endpoint `Basic256Sha256/SignAndEncrypt`, vertrauenswürdiges Client-Anwendungszertifikat, erfolgreiches Username/Password sowie Ablehnung eines falschen Passworts. Für `None` wird zusätzlich geprüft, dass anonymer Zugriff weiter funktioniert, optionale Username-Authentifizierung gültige Zugangsdaten akzeptiert, falsche Zugangsdaten abweist und keine Serverzertifikats- oder Trustlist-Dateien erzeugt. Der Pan-Regressionslauf lädt den Step aus einer versionierten KTR und ordnet drei Zeilen anhand des Felds `node_id` zwei Quell-NodeIds zu. Ein externer Client bestätigt Browse sowie die getrennten Endwerte `Temperature=22` und `Pressure=101`. Der Pan-Lauf für `0.9.4-SNAPSHOT` ist noch nicht bestätigt: Pan blieb während der Step-Initialisierung stehen, bevor der Testserver-Port geöffnet wurde. Noch offen sind Quellzeit/Status, Transformation-Stop/Portkonflikt als Regression, die manuelle Spoon-Prüfung der Sicherheitsdialoge, ein Pan-Lauf mit sicherer KTR sowie Windows-Build-/Laufzeitprüfung. Daher bleibt die ADR **Proposed** und der Serverstep-MVP auf Testbetrieb begrenzt.
