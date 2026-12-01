# PDI OPC UA Plugin

Ein Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo.

## Status

Erstes Entwicklungsziel: ein PDI-Transformation-Step, der OPC-UA-Werte per Polling liest und als Zeilen ausgibt. Zielumgebung ist PDI CE 9.4.0.0-343 mit Java 11.

## Vorläufiger Entwicklungsweg

1. Minimalen Step mit konfigurierbarem Endpoint, Namespace-URI, NodeIds, Polling-Intervall und Stichprobenzahl implementieren.
2. Milo 0.6.x als Java-11-kompatible Client-Linie anbinden.
3. Plugin-ZIP bauen und in der lokalen PDI-Installation laden.
4. Mit dem vorhandenen lokalen Simulator verbinden und Ausgabe in einer Transformation prüfen.
5. Danach Authentifizierung, Zertifikate, Subscriptions und Schreibzugriff priorisieren.

## Voraussetzungen

- PDI CE 9.4.0.0-343 (lokal entpackt, nicht Teil dieses Repositories)
- Temurin JDK 11.0.33.1 für den SDK-Build (System-Java 25 bleibt unverändert)
- Apache Maven 3.10.2
- Pentaho Maven `settings.xml` gemäß SDK-Projekt (nur falls die PDI-Abhängigkeiten nicht aus dem lokalen Runtime-Ordner bezogen werden)

## Lokale Installation

PDI liegt außerhalb dieses Repositories unter `../work/pdi-runtime/data-integration`. Der Runtime-Ordner ist absichtlich nicht versioniert.

Die Start- und Einrichtungshinweise stehen in [docs/local-setup.md](docs/local-setup.md).

## Bauen

Mit dem lokal eingerichteten PDI/JDK/Maven-Setup:

```bash
./scripts/build.sh
```

Das Plugin-ZIP landet unter `target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip`. Der lokale Build installiert die PDI-JARs aus `../work/pdi-runtime/data-integration` in den projektbezogenen Maven-Cache `../work/m2` und lädt Milo aus Maven Central.

Zum Ablegen in der lokalen PDI-Installation (Spoon vorher schließen):

```bash
./scripts/install-local.sh
```

Der erste Step liest kommaseparierte String-NodeIds, pro Abfrage eine Zeile je Node. Standardmäßig ist `Sequence` aus dem lokalen Simulator konfiguriert. Das Feld `value` wird vorerst als String ausgegeben.
