# Plugin aus GitHub herunterladen und installieren

Diese Anleitung baut das OPC-UA-Plugin aus dem GitHub-Quellcode und installiert es in eine vorhandene Linux-PDI-Installation.

## Voraussetzungen

- Pentaho Data Integration **9.4.0.0-343**
- JDK 11 für den Build
- Maven 3.6 oder neuer und Netzwerkzugriff auf Maven Central
- eine Linux-x86_64-PDI-Installation mit den Dateien `lib/kettle-core-9.4.0.0-343.jar`, `lib/kettle-engine-9.4.0.0-343.jar`, `lib/kettle-ui-swt-9.4.0.0-343.jar` und `libswt/linux/x86_64/swt.jar`

Andere PDI-Versionen und Plattformen wurden mit diesem Plugin-Build noch nicht geprüft.

## 1. Quellcode herunterladen

Öffne das [GitHub-Sammelrepository](https://github.com/kubischraumzentriert/pdi-plugin), klicke **Code → Download ZIP** und entpacke das Archiv. Das Plugin liegt im Unterverzeichnis `opc-ua-plugin/`.

Alternativ im Terminal:

```sh
git clone https://github.com/kubischraumzentriert/pdi-plugin.git
cd pdi-plugin/opc-ua-plugin
```

Nach dem Download des ZIP-Archivs entsprechend in das entpackte Verzeichnis `pdi-plugin-main/opc-ua-plugin/` wechseln.

Wenn das Repository bereits geklont wurde, vor dem Build den neuesten Stand von GitHub holen:

```sh
cd /pfad/zu/pdi-plugin
git fetch origin
git pull --ff-only origin main
cd opc-ua-plugin
```

`git fetch` aktualisiert die Remote-Referenzen. Der Fast-forward-Pull übernimmt anschließend `main` in den aktuellen lokalen Branch; bei lokalen Änderungen, die einen Fast-forward verhindern, diese zuerst sichern oder committen.

## 2. Vorhandene PDI- und JDK-Pfade setzen

`PDI_HOME` muss auf das Installationsverzeichnis zeigen, in dem `spoon.sh`, `lib/` und `plugins/` liegen. `PDI_JAVA_HOME` zeigt auf ein JDK 11:

```sh
export PDI_HOME="/pfad/zu/data-integration"
export PDI_JAVA_HOME="/pfad/zu/jdk-11"
```

Wenn Maven nicht im `PATH` liegt, zusätzlich den Pfad zur Maven-Ausführungsdatei setzen:

```sh
export MAVEN_BIN="/pfad/zu/apache-maven/bin/mvn"
```

## 3. Plugin-ZIP bauen

Im Verzeichnis `opc-ua-plugin/`:

```sh
./scripts/build.sh
```

Das fertige Paket liegt anschließend hier:

```text
target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip
```

Der Build verwendet die PDI-JARs aus `PDI_HOME`, sodass keine Pentaho-Zugangsdaten für ein Maven-Repository benötigt werden. Milo und weitere öffentliche Abhängigkeiten werden aus Maven Central geladen.

## 4. In PDI installieren

Spoon vollständig schließen. Im selben Terminal, in dem `PDI_HOME` gesetzt ist, ausführen:

```sh
./scripts/install-local.sh
```

Das Skript ersetzt den vorhandenen Plugin-Ordner `PDI_HOME/plugins/pdi-opcua-plugin`. Falls du dort eigene Dateien abgelegt hast, vorher eine Kopie dieses Ordners anlegen.

Alternativ das ZIP selbst entpacken:

```sh
unzip -o target/pdi-opcua-plugin-0.1.0-SNAPSHOT.zip -d "$PDI_HOME/plugins"
```

Danach Spoon aus derselben PDI-Installation starten:

```sh
export PENTAHO_JAVA_HOME="$PDI_JAVA_HOME"
"$PDI_HOME/spoon.sh"
```

Der Schritt **OPC UA Read** sollte in der Kategorie **Input** erscheinen. Spoon muss nach jeder Plugin-Installation neu gestartet werden.

## Fehlerbehebung

- **PDI-JAR nicht gefunden:** `PDI_HOME` muss direkt auf `data-integration/` zeigen, nicht auf den übergeordneten PDI-Ordner.
- **JDK 11 nicht gefunden:** `PDI_JAVA_HOME` muss auf das JDK-Verzeichnis zeigen, das den Ordner `bin/` enthält.
- **SWT-JAR nicht gefunden:** Diese Anleitung setzt Linux x86_64 voraus und erwartet `PDI_HOME/libswt/linux/x86_64/swt.jar`.
- **Step erscheint nicht:** Prüfen, ob das ZIP im Verzeichnis `PDI_HOME/plugins/pdi-opcua-plugin/` entpackt wurde, und Spoon vollständig neu starten.

Die Beschreibung der Security- und Polling-Einstellungen sowie des optionalen Testservers steht in [local-setup.md](local-setup.md).
