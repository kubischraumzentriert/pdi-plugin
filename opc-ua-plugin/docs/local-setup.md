# Lokale Entwicklungsumgebung

## Installierte Komponenten

| Komponente | Lokaler Pfad |
|---|---|
| Pentaho PDI CE 9.4.0.0-343 | `../work/pdi-runtime/data-integration` |
| Temurin JDK 11.0.33.1 | `../work/tools/java11` |
| Apache Maven 3.10.2 | `../work/tools/maven` |
| PDI-Benutzerprofil | `../work/pdi-home` |
| Pentaho-Metastore | `../work/pdi-home/metastore` |
| Beispieltransformationen | `../work/pdi-transformations` |

Die Werkzeuge liegen im lokalen Workspace, nicht im Git-Repository und ändern weder das System-Java noch systemweite Pakete.

## Plugin bauen

Vom Repository-Verzeichnis aus:

```sh
./scripts/build.sh
```

Das Skript stellt zunächst die installierten PDI-9.4-JARs und SWT-Klassen in den projektbezogenen Maven-Cache `../work/m2`, dann baut es das Plugin-ZIP. Milo wird aus Maven Central bezogen. Die Pentaho `settings.xml` wird für diesen lokalen Build nicht benötigt.

ZIP installieren (Spoon vorher schließen):

```sh
./scripts/install-local.sh
```

Danach Spoon über `../work/start-pdi.sh` starten. Das Plugin erscheint als Transformation-Step **OPC UA Read**, sofern die PDI-Plugin-Registrierung es korrekt erkannt hat.

## Spoon starten

Vom Arbeitsbereich aus den lokalen Starter verwenden:

```sh
../work/start-pdi.sh
```

Der Starter wählt JDK 11, das lokale PDI-Benutzerprofil und standardmäßig das helle `Kali-Light`-GTK-Theme, damit Spoon-Beschriftungen lesbar sind. Ein bereits gesetztes `GTK_THEME` wird beibehalten.

Der Starter setzt `PENTAHO_METASTORE_FOLDER` auf `../work/pdi-home/metastore`, damit PDI seine Sperrdatei im Projektarbeitsbereich anlegt. Beispiel-Transformationen bitte im Ordner `../work/pdi-transformations` speichern; `Downloads` liegt außerhalb des beschreibbaren Projektbereichs.

Für den Start auf dieser Linux-Umgebung wurde das im PDI-ZIP enthaltene SWT-JAR unter `data-integration/libswt/linux/x86_64/` entpackt und der vom Launcher erwartete `../libswt`-Pfad als lokaler Symlink angelegt. Diese Anpassungen betreffen nur die Runtime unter `work/pdi-runtime` und werden nicht versioniert.

PDI 9.4 startet, kann aber das SWT-Browser-Widget nicht initialisieren: Die mitgelieferte SWT-Bibliothek sucht nach WebKitGTK 4.0 bzw. 1.0; Kali stellt WebKitGTK 4.1 und 6.0 bereit. Der Fehler betrifft eingebettete Browser-Inhalte und ist für die OPC-UA-Step-Entwicklung nicht erforderlich. Die GTK-Meldungen zu `GDK_NATIVE_WINDOWS` und einer negativen Trennlinienbreite sind kosmetische Laufzeitwarnungen.

## OPC-UA-Testserver

Als lokaler Testserver dient eine lokale Kopie des eigenen Referenz-Repositories `kubischraumzentriert/opc_codesys_wiiremote`. Der Simulator läuft ohne Wii-Hardware und ohne PostgreSQL. Er bindet nur an localhost.

```sh
../work/start-opcua-simulator.sh
```

- Endpoint: `opc.tcp://127.0.0.1:4841/wii/`
- Namespace-URI: `urn:raspberry:wii-remote-adapter`
- String-NodeIds: `Sequence`, `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt`, `Connected`
- Die synthetischen Werte werden 10-mal pro Sekunde aktualisiert.
- Mit `Ctrl+C` den Simulator beenden.

Der Server vergibt den Namespace-Index. Der Client soll beim Verbinden die Namespace-URI auflösen und `ns=2` nicht fest codieren.
