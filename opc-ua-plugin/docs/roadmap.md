# Entwicklungsfahrplan

## Phase 1: Umgebung

- PDI CE 9.4.0.0-343 lokal entpacken.
- JDK 11 und Maven 3+ bereitstellen.
- Pentaho Maven-Konfiguration einrichten und SDK-Beispiele bauen.
- Start von Spoon und Kompatibilität der Laufzeit verifizieren.

## Phase 2: Plugin-Grundgerüst

- PDI SDK Step Plugin und Assembly als Basis übernehmen.
- Plugin-ID, Paketnamen und Artefaktversion festlegen.
- Minimale Step-Metadaten und Laufzeitklasse registrieren.
- ZIP bauen und im Plugin-Verzeichnis einer Testinstallation laden.

## Phase 3: OPC UA Funktion

- Eclipse Milo Client anbinden und Versions-/Java-Kompatibilität prüfen.
- Verbindungsparameter und Authentifizierung modellieren.
- NodeIds/Datentypen konfigurierbar machen.
- Erster vertikaler Anwendungsfall: lesen und als PDI-Zeilen ausgeben.
- Session, Subscription und Fehlerpfade beim Stoppen sauber schließen.

## Phase 4: Stabilisierung

- Verbindungsabbrüche, Timeouts und Zertifikatsprüfung behandeln.
- Laufzeit- und PDI-Versionen dokumentieren.
- Tests gegen einen lokalen OPC-UA-Testserver und Paketinstallation ergänzen.
- Erst nach erfolgreichem lokalem Stand ein Remote-Repository auswählen.

## MVP-Entscheidung

Der erste Step liest ausgewählte NodeIds per Polling und erzeugt pro Node und Abfrage einen PDI-Datensatz. Namespace wird anhand der URI zur Laufzeit aufgelöst. Die erste Version fokussiert auf anonymen/verbindungsbasierten Zugriff und String-Ausgabe der Werte; typisierte Ausgaben, Authentifizierung, Zertifikatsverwaltung, Browse, Subscriptions und Schreiben folgen später.

## Erste Implementierung

Maven-Projekt mit Eclipse Milo `0.6.16`, Java-11-Compilerziel, `@Step`-registrierter Metadatenklasse, einfachem SWT-Konfigurationsdialog, Laufzeit-Step und ZIP-Assembly ist angelegt. Der lokale Build greift auf die installierten PDI-9.4-JARs zurück, da die Pentaho-Artefaktadresse aus der aktuellen Umgebung nicht auflösbar war.
