# PDI OPC UA Plugin

Ein Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo.

## Status

Projektstart. Die lokale Entwicklungsumgebung enthält PDI CE 9.4.0.0-343 unter `../work/pdi-runtime/data-integration`.

## Vorläufiger Entwicklungsweg

1. Zielversion und Laufzeit festlegen (PDI 9.4, Java 11 als SDK-Baseline).
2. Plugin-Typ und ersten Anwendungsfall festlegen: voraussichtlich ein Transformation Step, der OPC-UA-Werte als PDI-Zeilen ausgibt.
3. SDK-Step-Beispiel und Plugin-Assembly aus `pentaho/pdi-sdk-plugins` als Gerüst verwenden.
4. Milo-Client separat kapseln: Endpunkt/Discovery, anonyme oder Benutzeranmeldung, Namespace/NodeIds und Subscription bzw. Polling.
5. PDI-Metadaten, Konfigurationsdialog, Laufzeit-Step und geordnetes Schließen der Session implementieren.
6. Paket bauen und in der lokalen PDI-Installation testen; anschließend Dokumentation und Kompatibilitätsmatrix ergänzen.

## Voraussetzungen

- PDI CE 9.4.0.0-343 (lokal entpackt, nicht Teil dieses Repositories)
- JDK 11 für den SDK-Build (aktuell auf dem System ist Java 25)
- Maven 3 oder neuer (aktuell nicht installiert)
- Pentaho Maven `settings.xml` gemäß SDK-Projekt

## Lokale Installation

PDI liegt außerhalb dieses Repositories unter `../work/pdi-runtime/data-integration`. Der Runtime-Ordner ist absichtlich nicht versioniert.
