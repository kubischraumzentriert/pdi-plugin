# Statusanker: PDI OPC UA Plugin

**Stand: 30. November 2026**

Dieser Statusanker hält den Projektstand und die nächsten Schritte fest. Bei weiterer Arbeit an diesem Projekt wird er nach relevanten Entscheidungen, Umgebungsänderungen und Implementierungsschritten aktualisiert.

## Ziel

Ein lokales Pentaho Data Integration Plugin für OPC UA auf Basis von Eclipse Milo entwickeln. Das erste Ziel ist eine funktionierende lokale Entwicklungs- und Testumgebung; ein Remote-Repository kommt erst später.

## Aktueller Stand

- Das lokale Git-Repository liegt unter `pdi-opcua-plugin`, Branch `main`; es ist noch kein Remote eingerichtet.
- Bisherige Commits: `393b369` (Projektstart) und `08b918f` (lokale Setup-Dokumentation).
- PDI CE **9.4.0.0-343** ist aus `~/Downloads/pdi-ce-9.4.0.0-343.zip` nach `../work/pdi-runtime/data-integration` entpackt.
- Temurin **JDK 11.0.33.1** und Apache Maven **3.10.2** liegen lokal in `../work/tools`. Das System-Java 25 wurde nicht geändert.
- Spoon startet über `../work/start-pdi.sh`. Der Starter setzt JDK 11, `KETTLE_HOME=../work/pdi-home` und standardmäßig `GTK_THEME=Kali-Light`; damit sind die Beschriftungen sichtbar. Ein explizit gesetztes `GTK_THEME` hat Vorrang.
- Das PDI-ZIP enthält SWT-Nativbibliotheken nur im SWT-JAR. Für diese lokale Runtime wurden sie entpackt und der erwartete `../libswt`-Symlink angelegt. Diese Änderungen liegen außerhalb des Git-Repositories.
- Die Oberfläche wurde gestartet und vom Nutzer mit dem hellen Theme als gut lesbar bestätigt.
- Das eigene Referenz-Repo `kubischraumzentriert/opc_codesys_wiiremote` wird als Testserver verwendet, ohne Änderungen am Remote oder Übernahme von Code ins Plugin. Ein dünner lokaler Checkout des Unterprojekts liegt unter `../work/opc_codesys_wiiremote`.
- Der vorhandene Python-OPC-UA-Server läuft lokal ohne Wii-Hardware im synthetischen Modus. Isolierte Python-3.12.16-venv mit `asyncua` 1.1.8, nur OPC-UA-Ausgabe, kein PostgreSQL. Die Testkonfiguration liegt unter `../work/opcua-wii-simulator.toml`; Starter: `../work/start-opcua-simulator.sh`.
- Testserver-Endpunkt: `opc.tcp://127.0.0.1:4841/wii/`; Namespace-URI: `urn:raspberry:wii-remote-adapter`. Aktuell beobachtete String-NodeIds: `Sequence`, `RawX`, `RawY`, `RawZ`, `AccelX`, `AccelY`, `AccelZ`, `CapturedAt`, `SessionId`, `Connected` sowie Button-Knoten. Der Namespace-Index ist beim Verbinden aufzulösen, nicht fest einzubauen.
- OPC-UA-Lese-Smoke erfolgreich: Sequenz stieg von 175 auf 180 und `AccelX` änderte sich von -71.0 auf -97.0. Der Serverprozess läuft aktuell weiter und bindet nur an localhost.

## Bekannte Laufzeitmeldungen

- SWT kann den eingebetteten Browser nicht öffnen. PDI 9.4 sucht über seine SWT-Bibliothek nach WebKitGTK 4.0 bzw. 1.0; Kali 2026.3 stellt 4.1 und 6.0 bereit. Die Browser-Fehlermeldung im Startprotokoll ist bekannt.
- Eingebettete Browser-Inhalte sind für den geplanten OPC-UA-Step nicht erforderlich. SWT selbst wird weiterhin für Spoon und Plugin-Dialoge verwendet.
- `GDK_NATIVE_WINDOWS` und `Negative content width` sind GTK-Warnungen; sie verhindern den Spoon-Start nicht.
- Keine alte WebKitGTK-Version installieren oder 4.1 als 4.0 verlinken, solange keine PDI-Funktion einen eingebetteten Browser benötigt.

## Vorläufige Entscheidungen

- Zielplattform für den ersten Entwicklungsstand: PDI 9.4.0.0-343 mit Java 11.
- Geplanter Plugin-Typ: Transformation Step.
- Vorläufiger erster Anwendungsfall: ausgewählte OPC-UA-NodeIds lesen und Werte als PDI-Zeilen ausgeben.
- Noch nicht festgelegt: Polling oder Subscription, Schreibzugriff, Browse/Discovery, Authentifizierungsarten und Ausgabe zusätzlicher Zeit-/Statuswerte.
- Für den ersten Integrationsnachweis ist das bestehende Testservermodell ausreichend: lesbare, wechselnde Werte in mehreren OPC-UA-Datentypen; ein separater generischer Testserver ist derzeit nicht nötig.
- Das Repository bleibt zunächst lokal; Remote-Veröffentlichung erst nach einem belastbaren lokalen Zwischenstand.

## Noch offen

- Pentaho Maven `settings.xml` lokal einrichten. Die Datei enthält Repository-Zugangsdaten und darf nicht ins Repository übernommen werden.
- Die Step- und Assembly-Beispiele aus `pentaho/pdi-sdk-plugins` als Gerüst prüfen.
- Plugin-ID, Maven-Koordinaten und konkrete Milo-Version für die Java-11-Baseline festlegen.
- Den MVP-Umfang für Lesen, Verbindungsparameter und Datenform festlegen.

## Nächste Schritte

1. Lokale Pentaho-Maven-Konfiguration sicher einrichten.
2. SDK-Step-Beispiel und Plugin-Assembly für PDI 9.4 prüfen.
3. Ein minimales PDI-Step-Grundgerüst bauen und in Spoon laden.
4. Milo-Client mit einem klar abgegrenzten Lese-Anwendungsfall integrieren.
5. Erst nach lokalem Paket- und Laufzeiterfolg Remote-Hosting besprechen.

## Projektpflege

Bei künftiger Arbeit an diesem Projekt diesen Statusanker aktualisieren, sobald sich Projektstand, Entscheidungen, Umgebung oder nächste Schritte ändern. Zugangsdaten und lokale Tool-Binaries bleiben außerhalb des Repositories.
