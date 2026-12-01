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

## Nächste Phase: Stabilisierung

- Speichern und Wiederöffnen der Step-Konfiguration in einer `.ktr`-Datei weiter prüfen.
- Gebrowste NodeId-Angaben beim Speichern und Wiederöffnen einer `.ktr`-Transformation prüfen.
- Fehlerpfade, ungültige NodeIds, Verbindungsabbrüche, Timeouts und Stop-Verhalten behandeln.
- Polling und Ressourcenschließung bei mehreren Steps/Kopien prüfen.
- Lokale manuelle Validierung als solche dokumentieren; automatisierte Tests noch ergänzen.

## Spätere Erweiterungen

- Typisierte PDI-Ausgabefelder statt String-Konvertierung.
- Zertifikatsprüfung und Authentifizierung.
- Erweiterte Browse/Discovery, Subscriptions und Schreibzugriff.
- Laufzeit- und PDI-Versionen breiter dokumentieren und automatisierte Tests ergänzen.
- Remote-Repository erst nach weiterem lokalem Fortschritt einrichten.

## MVP-Entscheidung

Der erste Step liest ausgewählte NodeIds per Polling und erzeugt pro Node und Abfrage einen PDI-Datensatz. Namespace wird anhand der URI zur Laufzeit aufgelöst. Die erste Version fokussiert auf anonymen/verbindungsbasierten Zugriff und String-Ausgabe der Werte; typisierte Ausgaben, Authentifizierung, Zertifikatsverwaltung, erweiterte Browse/Discovery, Subscriptions und Schreiben folgen später.

## Technische Eckdaten

Maven-Projekt mit Eclipse Milo `0.6.16`, Java-11-Compilerziel, `@Step`-registrierter Metadatenklasse, SWT-Konfigurationsdialog, Laufzeit-Step und ZIP-Assembly. Der lokale Build verwendet die PDI-9.4-JARs aus der installierten Runtime.
