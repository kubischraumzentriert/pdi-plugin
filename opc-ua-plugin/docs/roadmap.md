# Entwicklungsfahrplan

## Abgeschlossen: OPC UA Model Server V1 (`0.11.0-SNAPSHOT`)

- Korrekturpatch `0.11.2-SNAPSHOT`: Arbeitsplatz-NodeIds sind numerisch und von WorkplaceId/AssetId getrennt. 1.040 hat einen Gießbehälter/Gießturm mit zwei direkten Rührer-Komponenten sowie vier separat navigierbare Düsenkomponenten mit gemeinsamer, nicht steuernder Betätigungsbeschreibung. Der Machinery-Identifikationstyp leitet jetzt direkt von DI FunctionalGroupType ab; Pan prüft die tatsächlichen HasSubtype-Ziele per Namespace-URI und NodeId.
- UI-Folgepatch `0.11.1-SNAPSHOT`: Hilfe-Button im Model-Server-Dialog verweist auf die formatierte V1-Anleitung; beim fehlenden SWT-Browser wird eine kopierbare URL angezeigt, der Step bleibt offen.

- Neuer Server-Step lädt ein lokales NodeSet2 vor der ersten Eingangszeile, veröffentlicht den Modellbaum inklusive statischer Eigenschaften und beginnt gebundene Live-Variablen mit `Bad_WaitingForInitialData` ohne fingierten Good-Wert.
- Synthetisches Beispiel modelliert 1.035 Filling mit Bucket-Transport und 1.040 Casting mit zentralem Gießbehälter, Prozess-Snapshot sowie einer separaten Messposition des aktuellen Schusses. V1 veröffentlicht aktuelle Werte, keine Historie, Abschlussdatensätze oder Genealogie.
- Drei explizite Bindungen verwenden Quellkennung plus Quell-NodeId und Ziel-Namespace-URI plus typisierte NodeId. Leere Eingabewerte ändern das Ziel nicht; unbekannte Bindungen und nicht unterstützte Modellinhalte brechen mit Fehler ab.
- Core 1.05.07, DI 1.04.0, IA 1.01.4 und Machinery 1.04.2 sind lokal eingebettet und per Version geprüft. XML-Parser sperrt externe Entitäten und lädt keine Abhängigkeiten über das Netz.
- Java-11-Paketbuild: 102 Tests, 0 Fehler, 10 optionale Skips. Runtime-Integration prüft NodeSet-Laden, Wartezustand, statische Werte, alle drei aufeinanderfolgenden Einzelziel-Aktualisierungen und Namespace-URI-Auflösung bei verschobenem Namespace-Index. Pan mit isolierter PDI-Installation und unabhängigem asyncua-Client bestätigte die drei synthetischen Werte und Einheiten. Zusätzlich bestand die Regression des flachen OPC-UA-Servers.
- Gestufte Pan-Freigabe jetzt mit separater flacher Testquelle und unabhängigem Readback bestanden: zuerst Modell und `Bad_WaitingForInitialData` geprüft, dann drei Einzelwerte jeweils mit Nachweis, dass nur das gebundene Ziel aktualisiert wurde. Die Testquelle ist dokumentiert in `opc-ua-server/README.md`; KTR und Runner stehen in den Model-Server-Testressourcen und `scripts/`.
- Nicht geprüft: Spoon-Speichern/Wiederöffnen, Windows-Build/Pan/Spoon, sowie ein Ausfalltest mit absichtlich aus dem installierten ZIP entfernter Abhängigkeit. Gezielte Loader-/Runtime-Regressionen decken fehlende Abhängigkeit und Namespace-Verschiebung ab; diese ersetzen die genannten Plattformtests nicht.
- Vertragsquellen, Modellgrenzen, Abhängigkeitshashes und Pan-Anleitung: [Model Server V1](model-server-v1.md). Architekturvorschlag: [ADR-010](../../docs/adr/ADR-010-opcua-model-server-v1.md).

## Abgeschlossen: OPC UA Analyze (`0.10.0-SNAPSHOT`)

- Neuer read-only Input-Step mit zwei getrennten Modi: begrenzte Inventur und Aktivitätsanalyse über eine definierte Dauer.
- Inventur akzeptiert NodeId-Liste oder Startknoten, begrenzt Tiefe/Knotenzahl/Laufzeit und markiert unvollständige Läufe. Der optionale Lesetest unterscheidet `READABLE`, `READABLE_UNCERTAIN`, `NO_READ_RIGHT`, `NOT_FOUND`, `UNREADABLE` und `TYPE_MISMATCH`; `last_status` enthält den OPC-UA-Statuscode.
- Aktivität beobachtet nur ausgewählte Variablen. Erste Probe ist Baseline; Wertänderungen, Statuswechsel und Fortschritt der Quellzeit werden getrennt gezählt. Fehlende Zeitstempel, nicht lesbare Proben und Beobachtungslücken haben eigene Zähler.
- Versionierte KTRs und JSON-Output-Runner prüfen Inventur, Limit-Teilergebnis und Aktivität gegen den vorhandenen Simulator. Der zeitstempel- und status-only Fall ist in einer kontrollierten JUnit-Folge abgesichert.
- Linux-Spoon-Moduswechsel, Speichern/Wiederöffnen und Windows-Build/Pan/Spoon stehen noch als separate Plattform-/UI-Prüfungen aus.

## Abgeschlossen: Umgebung

- PDI CE 9.4.0.0-343, Temurin JDK 11 und Maven 3.10.2 lokal eingerichtet.
- Spoon startet mit dem lokalen Starter; GTK-Theme und Metastore-Verzeichnis sind gesetzt.
- SWT-Nativbibliotheken für die lokale Runtime vorbereitet. Das fehlende WebKitGTK betrifft eingebettete Browser-Inhalte und blockiert die Plugin-Entwicklung nicht.

## Abgeschlossen: Plugin-Grundgerüst und MVP

- Plugin-ID `OpcUaRead`, Maven-Koordinaten und Java-11-kompatible Milo-Version festgelegt.
- PDI-Step-Metadaten, Konfigurationsdialog, Laufzeit-Step, Datenklasse und Plugin-Assembly angelegt.
- ZIP gebaut und mit `scripts/install-local.sh` in der lokalen PDI-Installation installiert.
- SLF4J-Classloader-Kollision behoben, indem PDI-eigene `slf4j-api` nicht im Plugin-Paket mitgeliefert wird.
- Transformation mit dem lokalen Simulator ausgeführt: `Sequence` lieferte `37151` mit Status `Good`; JSON-Output wurde erzeugt.
- Step-Dialog um serverseitiges Browsen, Übernahme von Variablen und Tabellen-Vorschau konfigurierter Lesezeilen erweitert; Namespace-URI wird mit browsed NodeIds gespeichert.
- Browse-/Preview-Code erfolgreich für Java 11 gebaut, installiert und vom Nutzer in Spoon geprüft.
- Plugin um OPC-UA-Security-Policies, Nachrichtensicherheitsmodus, Username/Password, maskierte Passworteingabe und explizite Serverzertifikatsprüfung ergänzt. Die Auswahl gilt auch für Browse und Preview.
- Passwortspeicher als PDI-`Encrypted` oder Umgebungsvariablen-Referenz wie `${OPCUA_PASSWORD}`. PDI-`Encrypted` ist reversible Verschleierung, kein Hash und kein starker Verschlüsselungsschutz.
- Step-Dialog in **Verbindung & Lesen** und **Sicherheit** gegliedert. Polling ist optional; `poll count = 0` bedeutet unbegrenzt, positive Zahlen begrenzen die Durchläufe. Bei ausgeschaltetem Polling wird einmal gelesen.
- Lokalen asyncua-Simulator um konfigurierbare moderne Security-Policies, optionalen anonymen Zugriff, Umgebungsvariablen für einen Testaccount und persistente Serverzertifikate erweitert. Bisherige anonyme NoSecurity-Einstellung bleibt Standard.
- Trigger-Modus ergänzt: eigenes Register, auswählbarer Trigger-Node, Subscription-Intervall und absolutes Toleranzband. Die erste Subscription-Baseline löst keine Aufnahme aus; spätere Triggeränderungen starten einen Snapshot-Read aller Datenknoten.
- `capture_id` gruppiert die Zeilen jeder vollständigen Polling-Runde oder Trigger-Aufnahme. Trigger-Aufnahmezahl verwendet dieselbe Count-Einstellung; `0` bedeutet unbegrenzt. Trigger- und Polling-Modus sind gegenseitig exklusiv.
- Milo-Subscription und Snapshot-Read liegen in `OpcUaTriggerReader`, getrennt vom PDI-Step. Der Wert des Trigger-Knotens kommt aus der konkreten Subscription-Benachrichtigung statt aus einem späteren Read; so werden gepufferte Triggerwerte nicht als mehrfach identischer aktueller Wert ausgegeben. Bei überfüllter Trigger-Queue protokolliert der Step verworfene alte Ereignisse.
- JUnit-Regressionsprüfungen decken Baseline-Unterdrückung, Queue-Überlauf und PDI-XML-Boolean-Schreibweisen ab. Ein Opt-in-Integrationstest prüft Deadband `0` und positives absolutes Deadband gegen den lokalen Simulator.
- Versionierte, ausführbare KTR-Fixtures unter `src/test/resources/pdi/` und `scripts/test-pan-regression.sh` prüfen den tatsächlichen PDI-Lauf mit `pan`: Trigger mit Deadband `0`, positivem Deadband, 5-Sekunden-Subscriptionintervall samt eindeutigen Sequenzwerten, Polling und unbegrenzte Trigger-Aufnahme bis zum äußeren Stop. Die Suite kontrolliert exakte Aufnahme-/Durchlaufzahlen, Zeilenanzahl und gemeinsame `capture_id`-Gruppierung.
- `./scripts/build.sh` führt Unit- und Regressionstests aus. `OPCUA_INTEGRATION_TEST=true` aktiviert den zusätzlichen Test gegen den laufenden Simulator.
- Ab `0.3.0-SNAPSHOT` enthält die Linux-Pan-Suite zusätzlich ein dynamisches Eingabe-Fixture. Die Suite hat jetzt sechs Szenarien; der Lauf vom 2. Dezember 2026 bestand inklusive Prüfung von NodeId/Namespace-URI-Paaren, Eingabekontext und typisierten OPC-UA-Feldern. Windows-Runner und neuer Dialogmodus in Spoon sind noch gesondert zu prüfen.
- Diagnose- und Sicherheitsänderungen aus `feat/windows-linux-build-and-governance` werden mit dem Trigger-Branch integriert: explizite Trust-All-Option, Legacy-Policy-Warnung, angeglichene Client-Application-URI, Endpoint-IP-Korrektur und kopierbarer Verbindungsfehlerblock.
- Die KTR-Testtransformationen bleiben plattformneutral im Repository. Linux nutzt `test-pan-regression.sh`/`pan.sh`, Windows `test-pan-regression.ps1`/`pan.bat`; beide Runner erlauben eine Endpoint-Überschreibung über `OPCUA_TEST_ENDPOINT`.
- Die Maven-Builds führen Unit-/Regressionstests auch unter Windows aus. Die Milo-Live-Integration bleibt opt-in; Pan testet die versionierten KTR-Fixtures separat gegen einen erreichbaren Simulator.
- Der sichere `OPC UA Write`-Step `0.6.0-SNAPSHOT` wurde auf Linux in Spoon gegen den Secure-Mode-Simulator manuell geprüft; der Nutzer bestätigt, dass Schreiben funktioniert. Der Read-Step wurde in dieser Änderung nicht verändert.

## Abgeschlossen: OPC UA Read Fehlerpfad und Aufnahmelücken (`0.9.6-SNAPSHOT`)

- Bad- und optionales Uncertain-Routing verwenden OPC-UA-Statusbits und `BaseStep.putError`; `Good` bleibt im normalen Strom. Alle neuen Optionen sind standardmäßig aus und werden in PDI-XML gespeichert. Bei aktivierten Optionen ist ein Fehlerziel erforderlich.
- Optionale Lückenereignisse verwenden `event_type=CAPTURE_GAP` und stabile `OPCUA_GAP_*`-Codes. Reconnect meldet lokale Beobachtungszeiten ohne geschätzte Verlustzahl; Queue-Überläufe melden nur neu beobachtete verworfene Trigger.
- Java-11-Maven-Test bestand mit 64 Tests, 0 Fehlern und 7 optionalen Skips. Unit-Regressionen decken Legacy-KTR-Defaults, Speichern/Laden, Statusinformationen sowie Queue-Überlauf und deduplizierte Zählerdifferenzen ab.
- `scripts/test-pan-read-diagnostics.sh` bestand headless mit sechs Szenarien und CSV-Inhaltsprüfungen: statisches Batch-Lesen, dynamische NodeIds mit Zeilenkontext, Uncertain-Routing, drei Trigger-Aufnahmen, fehlendes Fehlerziel sowie Verbindungsabbruch während des Poll-Intervalls und Reconnect. Nach Neustart wurden genau ein Lückenereignis, leere unbekannte Verlustzahl, 5 Poll-Zyklen und 5 Bad-Fehlerdatensätze bestätigt. Ein künstlicher Queue-Überlauf im Pan-Lauf ist offen; der Überlauf-/Deduplizierungspfad ist durch Unit-Tests abgesichert.
- Java-11-Maven-Paketbuild für `0.9.6-SNAPSHOT` bestand; das ZIP wurde in die lokale Linux-PDI-Installation eingesetzt. Spoon-Dialoge und Windows-Build/Pan/Spoon sind nicht geprüft.

## OPC-UA-Server Frische-Diagnose bei stillem Eingang (`0.9.11-SNAPSHOT`)

- Fehler reproduziert: zwei verbundene, 6 Sekunden pollende Read-Schritte ließen den Server-Step auf `getRow()` warten; deshalb wurden abgelaufene Frischewerte nicht aktualisiert.
- Diagnose-Frische wird jetzt unabhängig vom Zeilenfluss zeitgesteuert aktualisiert. Ein eigener daemon Timer läuft nur bei aktivierter Diagnose und endet beim Server-Shutdown.
- Java-11-Maven: 78 Tests, 0 Fehler, 9 optionale Skips. Pan besteht für beide gleichzeitig stillen Quellen sowie den Fall A-still/B-aktiv. Das `0.9.11-SNAPSHOT`-ZIP ist lokal installiert; Spoon-Speichern/Wiederöffnen und Windows bleiben offen.

## OPC-UA-Server Mehrquellen-Gateway und Diagnose (`0.9.10-SNAPSHOT`)

- Ein gemeinsames optionales Mapping aus Quellkennung plus Quell-NodeId ordnet jede Messzeile genau einem veröffentlichten Ziel zu. Das Mapping bleibt generisch für OPC-UA Read, CSV und andere PDI-Eingänge; `null` ist kein Schreibauftrag. Bestehende Ein-Quellen-KTRs ohne neue XML-Tags behalten das alte NodeId-Mapping.
- Optionale Endpunktdiagnose veröffentlicht pro Quelle den letzten Gateway-Eingangszeitpunkt, den expliziten Quellenzustand und die Frische. Es wird kein `CONNECTED` aus Messwerten abgeleitet und kein Ausfall aus Stille ohne konfigurierte Altersgrenze erfunden.
- KTR-Fixture `src/test/resources/pdi/opcua-multi-source-diagnostics.ktr` und Anleitung `docs/examples/opcua-multi-source-diagnostics.md` ergänzen zwei getrennte Reader und einen gemeinsamen Server. `scripts/test-pan-multi-source-diagnostics.sh` startet SourceA temporär auf 4843 und lässt den bestehenden Simulator auf 4841 sowie einen weiteren auf 4842 unangetastet. Der Pan-Lauf begrenzt SourceA im Testlauf auf fünf Polls, danach prüft ein externer Milo-Client `STALE`, ein unverändertes `TemperatureA`/`LastInputAt` und weiterlaufendes `SequenceB`/B-Eingangszeit.
- Java-11-Maven-Test: **77 Tests, 0 Fehler, 8 optionale Skips**. Pan-Mehrquellenlauf und bestehende Einquellen-Gateway-Regression `scripts/test-pan-gateway.sh` bestanden. Legacy-XML-Defaults sowie Speicherung/Laden der Diagnoseoptionen sind durch Maven abgesichert. Plugin `0.9.10-SNAPSHOT` ist lokal installiert.
- Der Pan-Test hat keinen Netzwerkausfall und keine Wiederverbindung simuliert: Der Read-Step liefert kein fortlaufendes Quellenstatusfeld, deshalb bleibt `SourceState=UNKNOWN`; getestet wurde der Stale-Fall durch ausbleibende A-Zeilen bei weiterlaufendem B. Eine frühe unbegrenzte Zwei-Reader-Variante endete bei der temporären SourceA-Instanz mit `Bad_ConnectionClosed`; sie ist nicht Teil des bestandenen Nachweises, und die vorhandene Wiederverbindungslogik wurde in dieser Änderung nicht angepasst.
- Linux-Spoon-Speichern/Wiederöffnen und Windows-Build/Pan/Spoon stehen separat aus.

## Nächste Phase: Spoon- und Windows-Nachweise

- **`0.9.5-SNAPSHOT` gebaut und installiert:** Security-UI-Hinweise unterscheiden Trust-All (Serveridentität nicht prüfen, Zertifikatsaustausch bleibt aktiv) von der Server-Option für unverschlüsselte Username-Anmeldung bei `Policy None`. Der eigentliche Sicherheitsmodus und die Runtime-Semantik ändern sich nicht. Java-11-Paketbuild: 58 Tests, 0 Fehler, 7 optionale Tests übersprungen. Die manuelle Spoon-Prüfung steht aus.
- **`0.9.4-SNAPSHOT` umgesetzt, Java-11-Build bestanden:** Bei `SecurityPolicy=None` kann Username/Password ausdrücklich eingeschaltet werden, ohne dass der Server ein Zertifikat benötigt. Anonymer Zugriff bleibt Standard. Weil OPC UA das Passwort bei Token-Policy `None` unverschlüsselt überträgt, warnt der Dialog und der Laufzeitlog; sichere Policies behalten Zertifikat und Client-Trustlist. Milo-Integration prüft gültige und ungültige Zugangsdaten, die angekündigte Token-Policy und fehlende Zertifikatsdateien. Pan wurde nach Installation versucht, blieb jedoch während der Step-Initialisierung stehen, bevor der Serverport geöffnet wurde; Ursache offen. Manuelle Spoon-Prüfung steht aus.
- **Umgesetzt für `0.9.3-SNAPSHOT`, Linux-Pan sicher bestätigt:** Server-Sicherheitsregister mit `Basic256Sha256` und AES-Policies, `Sign`/`SignAndEncrypt`, Benutzername/Passwort sowie PDI-Encrypted/Environment-Variable. Neue Steps verwenden standardmäßig einen sicheren Endpoint. Das Serverzertifikat wird lokal stabil erzeugt und die Client-Trustlist validiert Anwendungszertifikate. `None` bleibt als ausdrücklich unsichere Testoption. Maven/Milo-Regression und der sichere Read aus der Nutzervorlage über Pan bestanden nach Aufnahme des PDI-Clientzertifikats in die Trustlist. Spoon-UI und Windows bleiben gesondert nachzuweisen.
- **Ohne Zertifikat im `None`-Modus umgesetzt:** `SecurityPolicy=None` zusammen mit `Message security mode=None` startet den Server ohne Serverzertifikat, privaten Schlüssel oder Client-Trustlist. Anonymer Zugriff ist Standard; Username/Password kann ausdrücklich aktiviert werden, wird über `None` jedoch unverschlüsselt übertragen. Die Integration prüft beide Betriebsarten. Sichere Policies behalten die notwendige Zertifikatsidentität und Client-Trust-Prüfung.

- **Umgesetzt und am 3. Dezember 2026 in Spoon bestätigt (`0.7.0-SNAPSHOT`):** Write-Browse mit Einzelknotenauswahl, manuellem Wert/Datentyp und alternativem Eingangszeilenmodus. Der Browse-Dialog verwendet die Verbindungseinstellungen des Write-Steps und dieselbe strukturierte Diagnose wie der Read-Step. Maven und Pan prüfen Metadaten, Kompatibilität zum alten Zeilenmodus, sicheren Einzel-Write mit Good-Status und Readback. Speichern/Wiederöffnen einer Transformation mit dem neuen Modus ist noch nicht separat bestätigt.
- Der einfache Schreibfall bleibt übersichtlich: ein ausgewählter Zielknoten, manuell eingetragener Wert und Datentyp. Optional kann der Nutzer Felder aus dem Vorgänger-Step übernehmen beziehungsweise zuordnen, wenn dynamische Eingabewerte benötigt werden.
- Speichern-Hinweis für Änderungen im OPC-UA-Step in Spoon bestätigt; Polling-Einstellungen nach Speichern wirksam.
- Neue Trigger-Register in Spoon prüfen, Transformation speichern und wieder öffnen.
- Windows- und Linux-Builds, JUnit-/Milo-Integrationstests und jeweils fünf Pan-Regressionsszenarien sind am 2. Dezember 2026 erfolgreich durchgelaufen. Linux verwendete eine native WSL-Kopie derselben PDI-9.4.0.0-343-Installation. Prüfdetails und Artefaktbeleg stehen im Statusanker.
- Verbleibend: Trigger-Register in Spoon auf beiden Plattformen öffnen, Transformation speichern/wieder öffnen und den JSON-Output im kombinierten Stand prüfen. Pan belegt den headless Lauf, nicht den Spoon-Dialog.
- Zusätzlich offen für `0.3.1-SNAPSHOT`: NodeIds in den Formen `ns=<Index>;...` und `nsu=<URI>;...` mit Pan prüfen; den dynamischen Modus mit optionalem Namespace-Index in Spoon öffnen, speichern und erneut laden.
- Sammel-Lesen ist in `0.3.1-SNAPSHOT` umgesetzt und unter Linux mit Pan gegen den Simulator geprüft. Offen sind Windows-Pan/Spoon-Nachweis sowie ein späterer Test mit langen Node-Listen, um Serverlimits und sinnvolle Batchgrößen zu bewerten.
- PDI-Variablen für Endpoint, Namespace-URI, Security/Login/Zertifikat und Laufzeitwerte sind bereits vorgesehen und werden im Step zur Laufzeit ersetzt. Ein PDI-Job kann diese Konfiguration an Kind-Transformationen übergeben; eine gemeinsame OPC-UA-Session wird dadurch nicht erzeugt und bleibt spätere Arbeit.
- Security-Register: Der Nutzer bestätigte, dass die Trust-All-Checkbox in Windows-Spoon funktioniert. Noch offen sind die manuelle Dialogprüfung unter Linux sowie der explizite Speichern-/Wiederöffnen-Nachweis in Spoon; die automatisierte JUnit-Prüfung deckt die PDI-Boolean-Kodierung (`Y`/`N`) ab.
- Endpoint-Diagnosefall mit einer konfigurierten IP und einem angekündigten Hostnamen mit Unterstrich reproduziert. Hostvergleich auf URI-Authority umgestellt, damit Unterstriche nicht mehr als fehlender Host behandelt werden; Regressionstests decken IPv4, IPv6 und DNS-Endpoint ab.
- Windows- und Linux-Build `0.1.1-SNAPSHOT` mit jeweils 12 Tests bestanden, einschließlich der beiden opt-in Live-Tests gegen den Podman-Simulator. Unter Linux bestanden außerdem alle fünf Pan-Szenarien gegen die versionierten KTR-Fixtures. Gitleaks 8.30.1 meldet keine Findings. Der Nutzer bestätigte, dass die IP-Auflösung am Zielsystem nach der Korrektur funktioniert und die Trust-All-Checkbox in Windows-Spoon funktioniert. Die Linux-Spoon-Dialogprüfung bleibt offen.
- PDI-Stop-Verhalten bei mehreren Step-Kopien prüfen; endliche und unbegrenzte Counts sowie `capture_id`-Gruppierung werden bereits durch die Pan-Suite geprüft.
- Namespace-URIs, nichtnumerische Trigger bei Deadband `0`, ungültige NodeIds, Verbindungsabbrüche, Timeouts und Stop-Verhalten prüfen.
- Polling und Ressourcenschließung bei mehreren Steps/Kopien in PDI prüfen.
- Sichere Verbindung und `${OPCUA_PASSWORD}` gegen einen Secure-Mode-Simulator manuell validieren.
- Zum Abschluss ein Benutzerhandbuch erstellen. Es muss die NodeId-Formen klar unterscheiden: `ns=<Index>;s=<Kennung>` mit Semikolon und die Browse-URI-Kurzform `nsu=<URI>|s=<Kennung>` mit Pipe, inklusive Hinweis, dass die URI stabiler als der Namespace-Index ist.
- Für `0.4.2-SNAPSHOT` Browse-Teiltextsuche, inkrementelle Trefferanzeige, laufenden Zähler, Abbrechen, Mehrfachauswahl im NodeId-Browser und die vergrößerte Step-Dialoghöhe manuell in Spoon prüfen. Trigger-Browse bleibt eine Einzel-Auswahl. Die Suche beschränkt die Adressraumtiefe auf 16, die Prüfung auf 10.000 Knoten und die Trefferliste auf 1.000 Einträge.
- Wildcard-/Mustersuche (`*`, `?`) ist als spätere Option vorgemerkt. Die aktuelle Teiltextsuche deckt den erkennbaren Bedarf ab; Musterunterstützung erst wieder aufnehmen, falls konkrete Suchfälle sie erfordern.

## Spätere Erweiterungen

- **Ausbaustufen nach `0.2.0-SNAPSHOT`:**
  1. **Umgesetzt in `0.2.0-SNAPSHOT`:** Wiederverbindung bei Transport-/Sessionfehlern mit Backoff von 1 bis 30 Sekunden, periodischer Verbindungstest im ruhenden Trigger-Modus, explizite Warnung bei möglichen Datenlücken und bestehende Queue-Überlaufmeldung. Ungültige Zugangsdaten/Zertifikate/NodeIds werden nicht als vorübergehende Netzwerkfehler wiederholt.
  2. **Umgesetzt in `0.2.0-SNAPSHOT`:** `value_native` transportiert Java/PDI-Serializable-Werte, `value_type` benennt den OPC-UA-Typ und `source_time` ist ein PDI-Datum. Bestehende Textfelder `value` und `source_timestamp` bleiben erhalten. Unsigned Integer werden ohne Werteverlust konvertiert, Arrays als Listen normalisiert; nicht unterstützte strukturierte Werte haben eine Textdarstellung samt `value_type`.
  3. **Umgesetzt in `0.3.0-SNAPSHOT`:** NodeId und Namespace-URI optional als getrennte, konfigurierbare Felder aus eingehenden PDI-Zeilen beziehen. Eingangszeilen werden gepuffert, gemeinsam aufgelöst und mit OPC-UA-Feldern mit `opcua_`-Präfix zurückgegeben; Polling und Trigger-Snapshots umfassen den gesamten eingehenden Knotensatz.
- **Weitere, getrennte Erweiterungen:**
  - OPC-UA-Events und Alarme abonnieren und die gewünschten Eventfelder/Filter auswählen.
  - Historische Werte über `HistoryRead` lesen; nur verfügbar, wenn der Server historische Daten unterstützt, einschließlich Behandlung von Continuation Points und partiellen Ergebnissen.
  - **Umgesetzt in `0.6.0-SNAPSHOT`:** eigener `OPC UA Write`-Step mit expliziter Typauswahl, Eingabefeldern aus dem Vorgänger-Step und Status je Eingangszeile. Der Nutzer hat das Schreiben in Spoon erfolgreich geprüft.
  - **Umgesetzt in `0.7.0-SNAPSHOT`:** Browse-Auswahl für genau einen Zielknoten, manueller Wert/Datentyp und separater Eingangszeilenmodus. Sammel-Schreiben und Wiederholungsstrategie folgen erst nach Laufzeitbelegen und Bedarf.
- Prozent-Deadband über `EURange` und weitere Subscription-Optionen prüfen.
- Sichere Verbindung gegen den Simulator prüfen, inklusive falscher Zugangsdaten, Zertifikatswechsel und Variable `${OPCUA_PASSWORD}`.
- Laufzeit- und PDI-Versionen breiter dokumentieren.
- Diagnosetest gegen die zwei entfernten OPC-UA-Server wiederholen und angekündigten Endpoint mit verwendetem Transport-Endpoint vergleichen.

## MVP-Entscheidung

Der Read-Step liest ausgewählte NodeIds einmal/per Polling oder im Trigger-Modus per Subscription mit anschließendem Snapshot-Read. Namespace wird anhand der URI zur Laufzeit aufgelöst. Der Entwicklungsstand unterstützt anonyme NoSecurity-Verbindungen sowie authentifizierte, zertifikatsgeprüfte sichere Verbindungen und ergänzt typisierte Ausgabe neben den kompatiblen Textfeldern. Der separate Write-Step bietet in `0.7.0-SNAPSHOT` Einzelknoten-Browse mit manuellem Wert sowie zeilenbasierte Eingabefelder.

## Technische Eckdaten

Maven-Projekt mit Eclipse Milo `0.6.16`, Java-11-Compilerziel, `@Step`-registrierter Metadatenklasse, SWT-Konfigurationsdialog, Laufzeit-Step und ZIP-Assembly. Der lokale Build verwendet die PDI-9.4-JARs aus der installierten Runtime.
