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
- Trigger-Modus ergänzt: eigenes Register, auswählbarer Trigger-Node, Subscription-Intervall und absolutes Toleranzband. Die erste Subscription-Baseline löst keine Aufnahme aus; spätere Triggeränderungen starten einen Snapshot-Read aller Datenknoten.
- `capture_id` gruppiert die Zeilen jeder vollständigen Polling-Runde oder Trigger-Aufnahme. Trigger-Aufnahmezahl verwendet dieselbe Count-Einstellung; `0` bedeutet unbegrenzt. Trigger- und Polling-Modus sind gegenseitig exklusiv.
- Milo-Subscription und Snapshot-Read liegen in `OpcUaTriggerReader`, getrennt vom PDI-Step. Der Wert des Trigger-Knotens kommt aus der konkreten Subscription-Benachrichtigung statt aus einem späteren Read; so werden gepufferte Triggerwerte nicht als mehrfach identischer aktueller Wert ausgegeben. Bei überfüllter Trigger-Queue protokolliert der Step verworfene alte Ereignisse.
- JUnit-Regressionsprüfungen decken Baseline-Unterdrückung, Queue-Überlauf und PDI-XML-Boolean-Schreibweisen ab. Ein Opt-in-Integrationstest prüft Deadband `0` und positives absolutes Deadband gegen den lokalen Simulator.
- Versionierte, ausführbare KTR-Fixtures unter `src/test/resources/pdi/` und `scripts/test-pan-regression.sh` prüfen den tatsächlichen PDI-Lauf mit `pan`: Trigger mit Deadband `0`, positivem Deadband, 5-Sekunden-Subscriptionintervall samt eindeutigen Sequenzwerten, Polling und unbegrenzte Trigger-Aufnahme bis zum äußeren Stop. Die Suite kontrolliert exakte Aufnahme-/Durchlaufzahlen, Zeilenanzahl und gemeinsame `capture_id`-Gruppierung.
- `./scripts/build.sh` führt Unit- und Regressionstests aus. `OPCUA_INTEGRATION_TEST=true` aktiviert den zusätzlichen Test gegen den laufenden Simulator.
- Diagnose- und Sicherheitsänderungen aus `feat/windows-linux-build-and-governance` werden mit dem Trigger-Branch integriert: explizite Trust-All-Option, Legacy-Policy-Warnung, angeglichene Client-Application-URI, Endpoint-IP-Korrektur und kopierbarer Verbindungsfehlerblock.
- Die KTR-Testtransformationen bleiben plattformneutral im Repository. Linux nutzt `test-pan-regression.sh`/`pan.sh`, Windows `test-pan-regression.ps1`/`pan.bat`; beide Runner erlauben eine Endpoint-Überschreibung über `OPCUA_TEST_ENDPOINT`.
- Die Maven-Builds führen Unit-/Regressionstests auch unter Windows aus. Die Milo-Live-Integration bleibt opt-in; Pan testet die versionierten KTR-Fixtures separat gegen einen erreichbaren Simulator.
- Plugin erfolgreich gepackt. Der sichere Dialog wurde noch nicht manuell in Spoon gegen den Secure-Mode-Simulator durchgespielt; `OpcUaConnection` blieb in der Trigger-Phase unverändert.

## Nächste Phase: UI- und Security-Regressionen prüfen

- Speichern-Hinweis für Änderungen im OPC-UA-Step in Spoon bestätigt; Polling-Einstellungen nach Speichern wirksam.
- Neue Trigger-Register in Spoon prüfen, Transformation speichern und wieder öffnen.
- Windows- und Linux-Builds, JUnit-/Milo-Integrationstests und jeweils fünf Pan-Regressionsszenarien sind am 2. Dezember 2026 erfolgreich durchgelaufen. Linux verwendete eine native WSL-Kopie derselben PDI-9.4.0.0-343-Installation. Prüfdetails und Artefaktbeleg stehen im Statusanker.
- Verbleibend: Trigger-Register in Spoon auf beiden Plattformen öffnen, Transformation speichern/wieder öffnen und den JSON-Output im kombinierten Stand prüfen. Pan belegt den headless Lauf, nicht den Spoon-Dialog.
- Security-Register prüfen: Trust-All-Checkbox direkt unter Policy/Mode sichtbar; standardmäßig aus; Aktivierung zeigt Warnung; Abbruch setzt sie zurück; bestätigter Zustand wird in der KTR gespeichert und bleibt nach erneutem Öffnen gesetzt. Die automatisierte JUnit-Prüfung deckt die PDI-Boolean-Kodierung (`Y`/`N`) ab; die sichtbare SWT-Checkbox bleibt ein manueller Spoon-UI-Prüfpunkt.
- Endpoint-Diagnosefall mit einer konfigurierten IP und einem angekündigten Hostnamen mit Unterstrich reproduziert. Hostvergleich auf URI-Authority umgestellt, damit Unterstriche nicht mehr als fehlender Host behandelt werden; Regressionstests decken IPv4, IPv6 und DNS-Endpoint ab.
- Windows- und Linux-Build `0.1.1-SNAPSHOT` mit jeweils 12 Tests bestanden, einschließlich der beiden opt-in Live-Tests gegen den Podman-Simulator. Unter Linux bestanden außerdem alle fünf Pan-Szenarien gegen die versionierten KTR-Fixtures. Gitleaks 8.30.1 meldet keine Findings. Der Nutzer bestätigte, dass die IP-Auflösung am Zielsystem nach der Korrektur funktioniert. Die manuelle Spoon-UI-Prüfung bleibt offen.
- PDI-Stop-Verhalten bei mehreren Step-Kopien prüfen; endliche und unbegrenzte Counts sowie `capture_id`-Gruppierung werden bereits durch die Pan-Suite geprüft.
- Namespace-URIs, nichtnumerische Trigger bei Deadband `0`, ungültige NodeIds, Verbindungsabbrüche, Timeouts und Stop-Verhalten prüfen.
- Polling und Ressourcenschließung bei mehreren Steps/Kopien in PDI prüfen.
- Sichere Verbindung und `${OPCUA_PASSWORD}` gegen einen Secure-Mode-Simulator manuell validieren.

## Spätere Erweiterungen

- Typisierte PDI-Ausgabefelder statt String-Konvertierung.
- Sichere Verbindung gegen den Simulator prüfen, inklusive falscher Zugangsdaten, Zertifikatswechsel und Variable `${OPCUA_PASSWORD}`.
- Prozent-Deadband über `EURange`, zusätzliche Subscription-Optionen und Schreibzugriff.
- Laufzeit- und PDI-Versionen breiter dokumentieren.
- Diagnosetest gegen die zwei entfernten OPC-UA-Server wiederholen und angekündigten Endpoint mit verwendetem Transport-Endpoint vergleichen.

## MVP-Entscheidung

Der Step liest ausgewählte NodeIds einmal/per Polling oder im Trigger-Modus per Subscription mit anschließendem Snapshot-Read. Namespace wird anhand der URI zur Laufzeit aufgelöst. Die aktuelle Version unterstützt anonyme NoSecurity-Verbindungen sowie authentifizierte, zertifikatsgeprüfte sichere Verbindungen; typisierte Ausgaben, Prozent-Deadband und Schreiben folgen später.

## Technische Eckdaten

Maven-Projekt mit Eclipse Milo `0.6.16`, Java-11-Compilerziel, `@Step`-registrierter Metadatenklasse, SWT-Konfigurationsdialog, Laufzeit-Step und ZIP-Assembly. Der lokale Build verwendet die PDI-9.4-JARs aus der installierten Runtime.
