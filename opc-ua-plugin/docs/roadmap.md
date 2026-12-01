# Entwicklungsfahrplan

## Abgeschlossen: Umgebung

- PDI CE 9.4.0.0-343, Temurin JDK 11 und Maven 3.10.2 lokal eingerichtet.
- Spoon startet mit dem lokalen Starter; GTK-Theme und Metastore-Verzeichnis sind gesetzt.
- SWT-Nativbibliotheken für die lokale Runtime vorbereitet. Das fehlende WebKitGTK betrifft eingebettete Browser-Inhalte und blockiert die Plugin-Entwicklung nicht.

## Abgeschlossen: Plugin-Grundgerüst und MVP

- Plugin-ID `OpcUaRead`, Maven-Koordinaten und Java-11-kompatible Milo-Version festgelegt.
- PDI-Step-Metadaten, Konfigurationsdialog, Laufzeit-Step, Datenklasse und Plugin-Assembly angelegt.
- ZIP gebaut und mit `scripts/install-local.sh` in der lokalen PDI-Installation installiert.
- SLF4J-Classloader-Kollision behoben, indem PDI-eigene `slf4j-api` nicht im Plugin-Paket mitgeliefert wird.
- Transformation mit dem lokalen Simulator ausgeführt: `Sequence` lieferte `37151` mit Status `Good`; JSON-Output wurde erzeugt.
- Step-Dialog um serverseitiges Browsen, Übernahme von Variablen und Tabellen-Vorschau konfigurierter Lesezeilen erweitert; Namespace-URI wird mit browsed NodeIds gespeichert.
- Browse-/Preview-Code erfolgreich für Java 11 gebaut, installiert und vom Nutzer in Spoon geprüft.
- Plugin um OPC-UA-Security-Policies, Nachrichtensicherheitsmodus, Username/Password, maskierte Passworteingabe und explizite Serverzertifikatsprüfung ergänzt. Die Auswahl gilt auch für Browse und Preview.
- Passwortspeicher als PDI-`Encrypted` oder Umgebungsvariablen-Referenz wie `${OPCUA_PASSWORD}`. PDI-`Encrypted` ist reversible Verschleierung, kein Hash und kein starker Verschlüsselungsschutz.
- Step-Dialog in **Verbindung & Lesen** und **Sicherheit** gegliedert. Polling ist optional; `poll count = 0` bedeutet unbegrenzt, positive Zahlen begrenzen die Durchläufe. Bei ausgeschaltetem Polling wird einmal gelesen.
- Lokalen asyncua-Simulator um konfigurierbare moderne Security-Policies, optionalen anonymen Zugriff, Umgebungsvariablen für einen Testaccount und persistente Serverzertifikate erweitert. Bisherige anonyme NoSecurity-Einstellung bleibt Standard.
- Podman-Container unter Ubuntu/WSL gebaut und gestartet. Windows erreicht den Server über die WSL-IP; ein OPC-UA-Client las `Sequence`, und der Nutzer bestätigte den Zugriff aus Spoon. Der anonyme Testzugriff ist auf Browse/Read ohne Write/Call beschränkt.
- Der Nutzer führte unter Windows eine Transformation mit dem Plugin aus: OPC-UA-Daten wurden empfangen und in eine JSON-Datei geschrieben. Der Windows-Ende-zu-Ende-Lauf ist damit bestätigt; detaillierte Outputfelder wurden nicht berichtet.
- Verbindungsdiagnosen in Browse, Preview und Laufzeit enthalten jetzt Endpoint-/Security-Kontext, eine nach bekannten Zugangsdaten bereinigte Ursachenkette und kontextbezogene Prüfhilfen. Browse und Preview zeigen den Diagnoseblock in kopierbaren mehrzeiligen Feldern.
- Bei einer Endpoint-IP überschreibt der Client nun einen abweichenden, vom Server angekündigten DNS-Hostnamen für die Verbindung mit der konfigurierten URL; dies adressiert `UnknownHostException` nach erfolgreicher Discovery. Windows-Build gegen PDI 9.4/JDK 11 war erfolgreich (Tests übersprungen); ein Browse-/Laufzeittest gegen die betroffenen entfernten Server steht noch aus.
- Die Diagnose gibt nun bei Verbindungsfehlern zusätzlich den angekündigten Endpoint und den tatsächlichen Transport-Endpoint aus. Damit lässt sich prüfen, ob eine verbleibende `UnknownHostException` aus der ausgewählten Serverantwort oder einer anderen Verbindungsphase stammt.
- Ursache `Bad_CertificateUriInvalid` untersucht: Milos Client-Application-URI wird jetzt identisch zur URI im PDI-Clientzertifikat gesetzt. Der Windows-Build gegen PDI 9.4/JDK 11 ist erfolgreich; ein erneuter Browse-Test auf dem betroffenen zweiten Rechner steht aus.
- Plugin erfolgreich gepackt (Build übersprang Tests); sicherer Dialog wurde noch nicht manuell in Spoon gegen den neu konfigurierten Simulator durchgespielt.

## Nächste Phase: Plattform-Validierung und Stabilisierung

- Speichern-Hinweis für Änderungen im OPC-UA-Step in Spoon bestätigt; Polling-Einstellungen nach Speichern wirksam.
- Windows-Build mit JDK 11, passender SWT-API und Transformationslauf erfolgreich. Als nächste Plattformprüfung den Linux-Build und einen begrenzten Linux-Transformationslauf nachweisen.
- Den Linux-Build und Plugin-Lauf nach Einführung der parallelen Windows-Skripte erneut nachweisen.
- Gebrowste NodeId-Angaben beim Speichern und Wiederöffnen einer `.ktr`-Transformation prüfen.
- Fehlerpfade für ungültige NodeIds, Verbindungsabbrüche während des Lesens, Timeouts und Stop-Verhalten weiter prüfen. Bei Verbindungsfehlern liefert das Plugin jetzt einen kopierbaren Diagnoseblock; ein Fehlerlauf auf einem zweiten Rechner steht noch aus.
- Polling und Ressourcenschließung bei mehreren Steps/Kopien prüfen.
- Lokale manuelle Validierung als solche dokumentieren; automatisierte Tests noch ergänzen.

## Spätere Erweiterungen

- Typisierte PDI-Ausgabefelder statt String-Konvertierung.
- Sichere Verbindung und neues Polling-Verhalten im Spoon gegen den Simulator prüfen, inklusive falscher Zugangsdaten, Zertifikatswechsel, Variable `${OPCUA_PASSWORD}`, endlicher und unendlicher Polls.
- Erweiterte Browse/Discovery, Subscriptions und Schreibzugriff.
- Laufzeit- und PDI-Versionen breiter dokumentieren und automatisierte Tests ergänzen.
- Weitere Code-, Build- und CI-Änderungen über Feature-Branch und PR nach `main` entwickeln; siehe `../../docs/development/WORKFLOW.md`.

## MVP-Entscheidung

Der erste Step liest ausgewählte NodeIds per Polling und erzeugt pro Node und Abfrage einen PDI-Datensatz. Namespace wird anhand der URI zur Laufzeit aufgelöst. Die aktuelle Version unterstützt anonyme NoSecurity-Verbindungen sowie authentifizierte, zertifikatsgeprüfte sichere Verbindungen; typisierte Ausgaben, erweiterte Browse/Discovery, Subscriptions und Schreiben folgen später.

## Technische Eckdaten

Maven-Projekt mit Eclipse Milo `0.6.16`, Java-11-Compilerziel, `@Step`-registrierter Metadatenklasse, SWT-Konfigurationsdialog, Laufzeit-Step und ZIP-Assembly. Der lokale Build verwendet die PDI-9.4-JARs aus der installierten Runtime.
