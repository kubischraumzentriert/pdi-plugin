# PDI OPC UA Plugin

Ein Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo.

## Status

Der erste MVP-Schritt **OPC UA Read** ist lokal gebaut, in PDI installiert und in Spoon gegen den lokalen Simulator ausgeführt worden. Die Transformation las `Sequence` erfolgreich und gab den Wert mit Status `Good` im JSON-Output aus. Zielumgebung ist PDI CE 9.4.0.0-343 mit Java 11.

Das GitHub-Sammelrepository ist [`kubischraumzentriert/pdi-plugin`](https://github.com/kubischraumzentriert/pdi-plugin). Dort liegt dieses Plugin in `opc-ua-plugin/`; der Testserver liegt daneben in `opc-ua-server/`.

## MVP-Funktion

- Der Dialog ist in **Verbindung & Lesen** und **Sicherheit** gegliedert.
- Endpoint, Namespace-URI und kommaseparierte String-NodeIds sind konfigurierbar. Polling ist optional: aus bedeutet ein Durchlauf; an bedeutet eine positive Polling-Anzahl oder `0` für unbegrenzte Durchläufe, mit Intervall dazwischen.
- Der Step löst die Namespace-URI zur Laufzeit auf und verbindet sich mit Eclipse Milo 0.6.16.
- **Browse…** öffnet den Server-Adressraum unter `Objects`; Variablen lassen sich auswählen und übernehmen. Ausgewählte NodeIds speichern ihre Namespace-URI, nicht nur den veränderlichen Namespace-Index.
- **Preview** liest die konfigurierte Node-Liste einmal und zeigt die Ausgabezeilen, Status, Quellzeitstempel und Datentyp in einer Tabelle.
- Wählbare OPC-UA-Security-Policies: `None`, `Basic256Sha256`, `Aes128_Sha256_RsaOaep` und `Aes256_Sha256_RsaPss`; dazu `Sign` oder `SignAndEncrypt`.
- Benutzername/Passwort sind für sichere Policies möglich. Das Passwortfeld ist maskiert. Zertifikatsprüfung erfolgt über ein vom Nutzer ausgewähltes Serverzertifikat; der Client erstellt seine Anwendungsidentität lokal unter `KETTLE_HOME/opcua-security`.
- Passwortspeicher: PDI-`Encrypted` oder Referenz wie `${OPCUA_PASSWORD}`. PDI-`Encrypted` wird von Pentaho reversibel verschleiert, ist kein kryptografischer Schutz und kein Hash. Für produktive Deployments kann die Variable aus der Laufzeitumgebung bereitgestellt werden.
- Für jede gelesene Node und Abfrage wird eine PDI-Zeile mit `node_id`, `value`, `status` und `source_timestamp` ausgegeben.
- `value` wird vorerst als String ausgegeben. Erweiterte Browse/Discovery, Subscriptions und Schreiben sind noch offen.

## Voraussetzungen

- PDI CE 9.4.0.0-343 (lokal entpackt, nicht Teil dieses Repositories)
- Temurin JDK 11.0.33.1 für den SDK-Build (System-Java 25 bleibt unverändert)
- Apache Maven 3.10.2
- Pentaho Maven `settings.xml` gemäß SDK-Projekt (nur falls die PDI-Abhängigkeiten nicht aus dem lokalen Runtime-Ordner bezogen werden)

## Lokale Installation

PDI liegt außerhalb dieses Repositories unter `../../work/pdi-runtime/data-integration`. Der Runtime-Ordner ist absichtlich nicht versioniert.

Die Start- und Einrichtungshinweise stehen in [docs/local-setup.md](docs/local-setup.md).

Eine Schritt-für-Schritt-Anleitung für authentifizierte, verschlüsselte Simulatorverbindungen steht ebenfalls dort.

Für das Herunterladen aus GitHub und die Integration in eine vorhandene PDI-Installation siehe [docs/install-from-github.md](docs/install-from-github.md).

## Bauen

Mit dem lokal eingerichteten PDI/JDK/Maven-Setup:

```bash
./scripts/build.sh
```

Das Plugin-ZIP landet unter `target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip`. Der lokale Build installiert die PDI-JARs aus `../../work/pdi-runtime/data-integration` in den projektbezogenen Maven-Cache `../../work/m2` und lädt Milo aus Maven Central.

Zum Ablegen in der lokalen PDI-Installation (Spoon vorher schließen):

```bash
./scripts/install-local.sh
```

Der erste Step liest kommaseparierte NodeIds, pro Abfrage eine Zeile je Node. Manuell eingegebene IDs verwenden die konfigurierte Namespace-URI; im Browser ausgewählte IDs tragen ihre eigene URI. Standardmäßig ist `Sequence` aus dem lokalen Simulator konfiguriert. Das Feld `value` wird vorerst als String ausgegeben.

## Commits

Commits erhalten künftig einen kurzen Titel und einen Beschreibungstext mit Zweck, wesentlichen Änderungen und Prüfergebnis. Zum Beispiel:

```text
Harden OPC UA step initialization

Exclude PDI-provided SLF4J from the plugin bundle to avoid a classloader
conflict. Rebuild and install the plugin; verify a Sequence read in Spoon.
```

Prüfergebnisse müssen konkret benannt werden: etwa Build erfolgreich, manuelle Spoon-Ausführung erfolgreich oder Tests nicht ausgeführt. Der lokale MVP-Commit `e674c44` hat nur einen Titel und keinen Beschreibungstext.
