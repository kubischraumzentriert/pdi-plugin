# Lokale Entwicklungsumgebung

## Installierte Komponenten

| Komponente | Lokaler Pfad |
|---|---|
| Pentaho PDI CE 9.4.0.0-343 | `../work/pdi-runtime/data-integration` |
| Temurin JDK 11.0.33.1 | `../work/tools/java11` |
| Apache Maven 3.10.2 | `../work/tools/maven` |
| PDI-Benutzerprofil | `../work/pdi-home` |

Die Werkzeuge liegen im lokalen Workspace, nicht im Git-Repository und ändern weder das System-Java noch systemweite Pakete.

## Maven verwenden

Vom Repository-Verzeichnis aus:

```sh
export JAVA_HOME="$(realpath ../work/tools/java11)"
export PATH="$(realpath ../work/tools/maven)/bin:$PATH"
mvn -version
```

Das PDI SDK verlangt außerdem seine Pentaho Maven `settings.xml` im Maven-Konfigurationsverzeichnis. Die Datei enthält Repository-Zugangsdaten und gehört nicht ins Repository. Wir richten sie beim SDK-Build lokal ein.

## Spoon starten

```sh
export PENTAHO_JAVA_HOME="$(realpath ../work/tools/java11)"
export KETTLE_HOME="$(realpath ../work/pdi-home)"
../work/pdi-runtime/data-integration/spoon.sh
```

Für den Start auf dieser Linux-Umgebung wurde das im PDI-ZIP enthaltene SWT-JAR unter `data-integration/libswt/linux/x86_64/` entpackt und der vom Launcher erwartete `../libswt`-Pfad als lokaler Symlink angelegt. Diese Anpassungen betreffen nur die Runtime unter `work/pdi-runtime` und werden nicht versioniert.

Beim Start weist PDI auf das fehlende alte `libwebkitgtk-1.0` hin. Die Oberfläche startet; einzelne eingebettete Browser-Funktionen können eingeschränkt sein.
