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

## Offene Produktentscheidung

Der erste Schritt ist derzeit als OPC-UA-Lese-Step skizziert. Schreibzugriff, Browse/Discovery, Subscriptions und unterstützte Authentifizierungsarten werden anhand des gewünschten ersten Einsatzfalls priorisiert.
