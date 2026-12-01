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
- Wählbare OPC-UA-Security-Policies: `None`, `Basic128Rsa15` (veraltet; nur für Kompatibilität), `Basic256Sha256`, `Aes128_Sha256_RsaOaep` und `Aes256_Sha256_RsaPss`; dazu `Sign` oder `SignAndEncrypt`.
- Benutzername/Passwort sind für sichere Policies möglich. Das Passwortfeld ist maskiert. Zertifikatsprüfung erfolgt über ein vom Nutzer ausgewähltes Serverzertifikat; der Client erstellt seine Anwendungsidentität lokal unter `KETTLE_HOME/opcua-security`.
- Die Application-URI in Milos Clientbeschreibung entspricht der URI im PDI-Clientzertifikat. Trust-All überspringt nur die Prüfung des Serverzertifikats; der Server prüft weiterhin die eigene Anwendungsidentität des Clients.
- Die Security-Option **Trust-All** akzeptiert bei sicheren Endpoints jedes Serverzertifikat. Sie ist standardmäßig aus, muss ausdrücklich bestätigt werden und wird in der Transformation gespeichert. Dadurch wirkt sie in Browse, Preview und beim Transformationslauf. Sie ist unsicher und nur für kontrollierte Tests gedacht; für Produktion ausgeschaltet lassen und das Serverzertifikat explizit auswählen.
  - Verbindungsdiagnosen zeigen Endpoint, gewählte Policy und Modus, Anmeldeart, Zertifikatsprüfung, eine nach Zugangsdaten bereinigte Java/Milo-Ursachenkette und einen passenden nächsten Prüfschritt. Username und Passwort werden nicht ausgegeben. In Browse und Preview ist der Diagnoseblock markier- und kopierbar. Wenn der Server keine passende Endpoint-Kombination anbietet, listet die Ursache die angebotenen Endpoints und User-Token-Typen auf. Bei einer Verbindungsstörung wird zusätzlich der vom Server angekündigte Endpoint mit der tatsächlich gewählten Transport-URL angezeigt.
  - Wird der konfigurierte Endpoint als IP-Adresse angegeben und meldet der OPC-UA-Server für die passende Security-Kombination einen abweichenden Hostnamen zurück, verbindet sich der Client mit der konfigurierten Endpoint-URL. Dadurch scheitert die Verbindung nicht an einem internen oder vom PDI-Rechner unbekannten Namen aus der Server-Discovery.
- Passwortspeicher: PDI-`Encrypted` oder Referenz wie `${OPCUA_PASSWORD}`. PDI-`Encrypted` wird von Pentaho reversibel verschleiert, ist kein kryptografischer Schutz und kein Hash. Für produktive Deployments kann die Variable aus der Laufzeitumgebung bereitgestellt werden.
- Für jede gelesene Node und Abfrage wird eine PDI-Zeile mit `node_id`, `value`, `status` und `source_timestamp` ausgegeben.
- `value` wird vorerst als String ausgegeben. Erweiterte Browse/Discovery, Subscriptions und Schreiben sind noch offen.

## Voraussetzungen

- Pentaho PDI CE **9.4.0.0-343** (außerhalb dieses Repositories installiert)
- JDK 11 und Maven 3.6 oder neuer
- Für den Build die zur Plattform passende SWT-Datei der PDI-Installation:
  - Windows x64: `PDI_HOME/libswt/win64/swt.jar`
  - Linux x86_64: `PDI_HOME/libswt/linux/x86_64/swt.jar`
- Netzwerkzugriff auf Maven Central für Eclipse Milo und weitere öffentliche Abhängigkeiten

## Bauen und lokal installieren

Der Build verwendet `PDI_HOME` als Verzeichnis `data-integration` und `PDI_JAVA_HOME` als JDK-11-Pfad. `MAVEN_BIN` kann gesetzt werden, wenn Maven nicht im `PATH` liegt. Das Build-Ergebnis ist ein gemeinsames ZIP; die lokale PDI-Installation bleibt betriebssystemspezifisch. Der Build- und Installationsablauf ist in [docs/install-from-github.md](docs/install-from-github.md) beschrieben.

Windows PowerShell (aus `opc-ua-plugin/`):

```powershell
$env:PDI_HOME = 'C:/Pfad/zu/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
.\scripts\build.bat
.\scripts\install-local.bat
```

Linux:

```sh
export PDI_HOME='/pfad/zu/data-integration'
export PDI_JAVA_HOME='/pfad/zu/jdk-11'
./scripts/build.sh
./scripts/install-local.sh
```

Spoon vor der Installation vollständig schließen. Ein vorhandener Plugin-Ordner wird als Sicherung umbenannt; anschließend Spoon neu starten. Lokale Runtime-Dateien und Maven-Caches werden nicht versioniert.

Die Start- und Einrichtungshinweise stehen außerdem in [docs/local-setup.md](docs/local-setup.md). Dort ist auch der authentifizierte Simulatorbetrieb dokumentiert.

Der erste Step liest kommaseparierte NodeIds, pro Abfrage eine Zeile je Node. Manuell eingegebene IDs verwenden die konfigurierte Namespace-URI; im Browser ausgewählte IDs tragen ihre eigene URI. Standardmäßig ist `Sequence` aus dem lokalen Simulator konfiguriert. Das Feld `value` wird vorerst als String ausgegeben.
