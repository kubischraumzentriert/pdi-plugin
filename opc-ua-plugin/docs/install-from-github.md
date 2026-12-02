# Plugin aus GitHub herunterladen und installieren

Diese Anleitung baut das OPC-UA-Plugin aus dem Sammelrepository und installiert es in eine vorhandene PDI-Installation unter Windows oder Linux.

## Voraussetzungen und Supportgrenze

- Pentaho Data Integration CE **9.4.0.0-343**
- JDK 11 für den Build
- Maven 3.6 oder neuer
- Netzwerkzugriff auf Maven Central für Eclipse Milo und weitere öffentliche Abhängigkeiten
- Eine PDI-Installation mit den drei 9.4.0.0-343-JARs unter `lib/`
- Das plattformspezifische SWT-JAR:
  - Windows x64: `libswt/win64/swt.jar`
  - Linux x86_64: `libswt/linux/x86_64/swt.jar`

Der Quellcode und das erzeugte ZIP sind gemeinsam. Build-/Installationsskripte und SWT-Compile-Klassen sind plattformspezifisch. Das ZIP enthält den Plugin-Ordner `pdi-opcua-plugin/` als oberstes Verzeichnis. Das Installationsskript entpackt es nach `PDI_HOME/plugins/`; Spoon lädt den Step nach einem vollständigen Neustart. Das Paketformat ist Accepted, der beidseitige Spoon-Lauf wird noch separat validiert; den aktuellen Nachweisstand nennt `../statusanker.md`.

## 1. Quellcode laden

```text
https://github.com/kubischraumzentriert/pdi-plugin
```

Klonen und in das Plugin-Projekt wechseln:

```sh
git clone https://github.com/kubischraumzentriert/pdi-plugin.git
cd pdi-plugin/opc-ua-plugin
```

## 2. Pfade setzen

`PDI_HOME` zeigt direkt auf `data-integration`, also auf das Verzeichnis mit `lib/`, `plugins/` und dem Spoon-Starter. `PDI_JAVA_HOME` zeigt auf ein JDK 11. `MAVEN_BIN` ist optional, wenn Maven im `PATH` liegt. `PDI_MAVEN_REPO` kann optional einen anderen lokalen Maven-Cache setzen. Der Windows-Build verwendet standardmäßig einen eigenen Cache unter `work/m2-windows`.

### Windows PowerShell

```powershell
$env:PDI_HOME = 'C:/Pfad/zu/data-integration'
$env:PDI_JAVA_HOME = 'C:/Pfad/zu/jdk-11'
$env:MAVEN_BIN = 'C:/Pfad/zu/apache-maven/bin/mvn.cmd'
```

### Linux

```sh
export PDI_HOME='/pfad/zu/data-integration'
export PDI_JAVA_HOME='/pfad/zu/jdk-11'
export MAVEN_BIN='/pfad/zu/apache-maven/bin/mvn'
```

## 3. Plugin-ZIP bauen

Im Verzeichnis `opc-ua-plugin/`:

Windows:

```powershell
.\scripts\build.bat
```

Linux:

```sh
./scripts/build.sh
```

Das Paket entsteht unter `target/pdi-opcua-plugin-<version>.zip`, wobei `<version>` aus der `pom.xml` übernommen wird. Die Skripte installieren die PDI-API-JARs aus `PDI_HOME` in den lokalen Maven-Cache; Eclipse Milo wird aus Maven Central geladen. Es werden keine Pentaho-Maven-Zugangsdaten benötigt.

Der Build führt die versionierten JUnit-Unit-/Regressionstests mit aus. Die ausführbaren PDI-Transformationen liegen unter `src/test/resources/pdi/`; zum Ausführen mit Pan siehe [local-setup.md](local-setup.md). Windows verwendet `test-pan-regression.ps1` und `pan.bat`, Linux `test-pan-regression.sh` und `pan.sh`. Beide Runner können mit `OPCUA_TEST_ENDPOINT` auf die vom jeweiligen PDI-Rechner erreichbare Simulatoradresse gesetzt werden.

## 4. In PDI installieren

Spoon vollständig schließen. Installieren:

Windows:

```powershell
.\scripts\install-local.bat
```

Linux:

```sh
./scripts/install-local.sh
```

Ein vorhandener Ordner `PDI_HOME/plugins/pdi-opcua-plugin` wird vor der Installation als datierter Sicherungsordner behalten. Nach einer erfolgreichen Installation Spoon neu starten. Unter Windows startet die vorhandene Installation typischerweise über `spoon.bat`; unter Linux über `spoon.sh`.

## Fehlerbehebung

- **PDI-JAR nicht gefunden:** `PDI_HOME` muss direkt auf `data-integration/` zeigen, nicht auf den übergeordneten PDI-Ordner.
- **JDK 11 nicht gefunden:** `PDI_JAVA_HOME` muss auf ein JDK-Verzeichnis mit `bin/java` und `bin/jar` zeigen. Ein neueres System-Java genügt nicht.
- **SWT-JAR nicht gefunden:** Prüfe den passenden Pfad `PDI_HOME/libswt/win64/swt.jar` oder `PDI_HOME/libswt/linux/x86_64/swt.jar`.
- **Maven nicht gefunden:** Setze `MAVEN_BIN` auf `mvn.cmd` (Windows) beziehungsweise `mvn` (Linux) oder füge Maven dem `PATH` hinzu.
- **Step erscheint nicht:** Prüfe `PDI_HOME/plugins/pdi-opcua-plugin/` und starte Spoon vollständig neu.

Die Security- und Polling-Einstellungen sowie den Testserver beschreibt [local-setup.md](local-setup.md).
