# Changelog

## 0.12.2-SNAPSHOT

- Die Source-NodeId-Zelle des Model Servers bietet editierbare Vorschläge aus vorhandenen Bindungen sowie aus passenden Constant-Werten und festen OPC-UA-Read-Konfigurationen der Vorgänger an.

## 0.12.1-SNAPSHOT

- Der Model Server bietet eine lokale Knotenauswahl für das Zielfeld der Bindungstabelle. Der Modellbaum kopiert über das Kontextmenü den vollständigen Modellpfad.

## 0.12.0-SNAPSHOT

- Der OPC-UA-Read-Step zeigt den BrowseName in der Vorschau und gibt ihn je Messzeile als `browse_name` aus (`opcua_browse_name` bei dynamischen Eingangszeilen). Die Namen werden gesammelt beim Verbindungsaufbau gelesen.
- Das Model-Server-Beispiel `opcua-model-server-v1-read-wide.ktr` liest mehrere Nodes in einem Read-Step und formt die zeilenweise Wertefolge mit dem PDI-Denormaliser streaming zu einer Zeile pro `capture_id` um. Numerische Werte werden nach dem Pivotieren mit explizitem Dezimalpunkt konvertiert; so wird etwa `42.5` unter Windows nicht localeabhängig als `425` ausgegeben.

## 0.11.2 — 2026-12-09

- Das Windows- und Linux-Buildskript installieren die lokale PDI-`metastore`-Abhängigkeit jetzt vor dem Maven-Build. PDI-9.4-Windows-Paketbuild: 103 Tests bestanden, 10 optionale Skips. Das Plugin-ZIP enthält die MIT-Projektlizenz, `THIRD-PARTY-NOTICES`, die Lizenztexte und Upstream-Hinweise für alle 29 mitgelieferten Runtime-JARs.
- Die Read-Metadaten-Tests initialisieren den PDI-Passwort-Encoder wie die Server-Metadaten-Tests. Damit laufen XML-Speicher-/Ladetests auch ohne vorherigen PDI-Programmstart reproduzierbar.
- Die Model-Server-Beispielinstanz verwendet für die Arbeitsplätze stabile numerische NodeIds `i=1000` und `i=2000` mit getrennten `WorkplaceId`- und synthetischen `AssetId`-Werten. Der Gießbehälter/Gießturm ist als ein Objekt modelliert, seine beiden Rührer hängen direkt darunter; vier Düsen sind getrennte Komponenten mit gemeinsamer, nur beschreibender Betätigung. `MachineryItemIdentificationType` hat jetzt DI `FunctionalGroupType` als direkten Basistyp. Unit- und gestufte Pan-Regressionen prüfen Modellstruktur, Wartezustände und echte `HasSubtype`-Referenzen.
- `0.11.1-SNAPSHOT`: Der **OPC UA Model Server** erhält einen Hilfe-Button, der die formatierte Anleitung im Standardbrowser öffnet. Wenn kein Browser verfügbar ist, zeigt der Rückfall-Dialog die kopierbare URL und lässt den Step-Dialog mit ungespeicherten Eingaben offen.
- `0.11.0-SNAPSHOT`: Neuer **OPC UA Model Server** lädt ein lokal eingebettetes NodeSet2-Modell vor dem ersten Eingangsdatensatz und aktualisiert ausschließlich explizit gebundene Variablen. V1 enthält eine synthetische Instanz für 1.035 Filling und 1.040 Casting; die begrenzte NodeSet-Implementierung lehnt nicht unterstützte Modellkonstrukte ab. Java-11-Maven-Suite: 102 Tests bestanden, 0 Fehler, 10 optionale Skips. Pan mit isolierter PDI-Laufzeit und unabhängigem asyncua-Client bestätigte Modellbaum, Machinery-Identifikation, Einheiten und drei Live-Werte. Eine separate flache Quelle auf Port 4846 und eine trigger-gesteuerte KTR belegen zusätzlich die Wartezustände vor Eingabe sowie gestufte Einzelziel-Aktualisierungen. Spoon und Windows sind nicht geprüft.
- `0.10.5-SNAPSHOT`: Pro Quelle sind Eingangszeit, Frischeberechnung und Veröffentlichung jetzt gemeinsam synchronisiert. Dadurch kann ein bereits berechneter Timer-Status `STALE` keine später eingegangene Zeile überholen und `FRESH` zurücksetzen. Ein deterministischer Parallelitätstest deckt die Reihenfolge ab; der Pan-Mehrquellentest prüft beide Quellen erst `STALE` und danach nur B wieder `FRESH`, während A `STALE` bleibt.
- `0.10.4-SNAPSHOT`: Read, Write und Analyze erhalten einen **Hilfe**-Button im Dialogfuß. Jeder Button öffnet die passende bestehende Anleitung als formatierten GitHub-Blob; bei fehlgeschlagenem Browserstart zeigt ein gemeinsamer, kopierbarer URL-Rückfall die jeweilige Adresse. Der Server-Step verwendet denselben Hilfemechanismus.
- `0.10.3-SNAPSHOT`: Der OPC-UA-Server-Step öffnet seine formatierte GitHub-Anleitung über **Hilfe** im Standardbrowser. Der Button lässt den Step-Dialog und seine ungespeicherten Eingaben offen. Wenn kein Browser geöffnet werden kann, zeigt ein separates Fenster die auswählbare URL zum Kopieren.
- `0.10.2-SNAPSHOT`: Aktivitätsanalyse meldet `UNCHANGED_IN_WINDOW` erst nach mindestens zwei lesbaren Proben; null Proben bleiben `UNREADABLE`, eine Probe ist `INSUFFICIENT_READABLE_SAMPLES`. Die rekursive Inventur verfolgt jetzt hierarchische Referenzen unter Variablen, exportiert Properties mit vollständigem Browse-Pfad und markiert ausgelassene Unterknoten an Tiefenlimits als unvollständig. Regressionen decken Ergebniszustände, eine kontrollierte Variable-Property-Hierarchie und den expliziten nicht-rekursiven NodeId-Modus ab.
- `0.10.1-SNAPSHOT`: Eigenständiges Analyze-Step-Icon kombiniert OPC-UA-Knoten mit Lupe und Analysekurve, damit es sich visuell vom Read-Step unterscheidet.
- `0.10.0-SNAPSHOT`: Neuer rein lesender `OPC UA Analyze`-Step mit begrenzter Inventur (Startknoten oder explizite NodeIds) und zeitlich begrenzter Aktivitätsanalyse. Ausgabe trennt Wertänderungen, Statuswechsel und Fortschritt der SourceTimestamp; versionierte JSON-Output-KTRs und Pan-Inhaltsprüfungen dokumentieren beide Modi.
- `0.9.11-SNAPSHOT`: Die Frische-Diagnose wird unabhängig vom PDI-Zeilenfluss zeitgesteuert aktualisiert. Dadurch wechseln auch mehrere verbundene, aber momentan stille Quellen zuverlässig zu `STALE`; der Timer wird beim Stop des Server-Steps beendet. Eine Pan-Regression deckt sowohl einen stillen Quellenzweig bei weiterlaufender Quelle B als auch zwei gleichzeitig stille Polling-Zweige ab.
- `0.9.10-SNAPSHOT`: Der OPC-UA-Server-Step kann Messzeilen über `source_id` plus Quell-`node_id` auf mehrere Zielvariablen abbilden. Optionale Diagnoseknoten melden je Quelle den letzten Gateway-Eingang, einen ausschließlich explizit gesetzten Zustand (`UNKNOWN` ohne Signal) sowie `FRESH`/`STALE`/`UNMONITORED`. Eine versionierte Mehrquellen-KTR und Pan-Regression sind ergänzt.
- `0.9.9-SNAPSHOT`: Die Löschaktion verwendet jetzt die beim Tabellenklick erfassten SWT-Zeilenobjekte. So bleibt eine zusammenhängende oder nicht zusammenhängende Mehrfachauswahl auch erhalten, wenn der Tabellenfokus beim Klick auf **„Ausgewählte löschen“** wechselt. Der Nutzer hat Mehrfachauswahl und **„Alle löschen“** am 7. Dezember 2026 in Linux-Spoon bestätigt.
- `0.9.8-SNAPSHOT`: Korrigiert **„Alle löschen“** im OPC-UA-Server-Step: Die Bestätigung verwendet die SWT-OK/Abbrechen-Schaltflächen; bei OK werden sämtliche Tabellenzeilen entfernt.
- `0.9.7-SNAPSHOT`: Der Variablenimport im OPC-UA-Server-Step heißt **„Aus Vorgänger-Step importieren“** und bietet direkte Vorgänger an. CSV- und andere geeignete Steps importieren alle angebotenen Felder; der Import fester OPC-UA-Read-NodeIds bleibt erhalten.
- Die Variablentabelle erlaubt Mehrfachauswahl. **„Ausgewählte löschen“** entfernt die markierten Zeilen; **„Alle löschen“** fragt mit **Ja/Abbrechen** nach. Erst **OK** übernimmt Änderungen, **Abbrechen** verwirft sie. Leere Listen lassen sich im bestehenden KTR-Format speichern.
- Java-11-Maven-Paketbuild: 67 Tests, 0 Fehler, 7 optionale Skips. Die automatisierten Regressionen prüfen den generischen Feldimport samt Typzuordnung und das Speichern/Laden einer leeren Variablenliste. Linux-Spoon-Prüfung der Import- und Löschdialoge sowie des Speichern/Wiederöffnen-Ablaufs steht noch aus.

- `0.9.6-SNAPSHOT`: Der Read-Step kann Status `Bad` optional auf den nativen PDI-Fehlerpfad leiten; `Uncertain` ist separat schaltbar und bleibt standardmäßig im normalen Datenstrom. Optional meldet er beobachtete Verbindungsunterbrechungen und nachgewiesene Trigger-Queue-Verluste als strukturierte Diagnoseereignisse. Optionen sind für bestehende Transformationen standardmäßig aus.
- `0.9.5-SNAPSHOT`: Die Sicherheitshinweise trennen klar die beiden Funktionen: Trust-All umgeht nur die Prüfung der Serveridentität; Zertifikate bleiben bei `Sign`/`SignAndEncrypt` für den sicheren Kanal nötig. Die Server-Checkbox kennzeichnet nun ausdrücklich, dass Username/Password nur bei `Policy None` und unverschlüsselt verwendet wird.
- `0.9.4-SNAPSHOT`: Bei `SecurityPolicy=None` kann Username/Password ausdrücklich eingeschaltet werden, während der Server zertifikatslos bleibt. Der Step warnt in GUI und Log, dass Zugangsdaten ohne Transportverschlüsselung im Klartext übertragen werden. Anonymer Zugriff bleibt der Standard für `None`; sichere Policies behalten Zertifikat und Client-Trustlist.
- `0.9.3-SNAPSHOT`: Der OPC-UA-Server startet standardmäßig mit `Basic256Sha256`/`SignAndEncrypt`, Username/Password, persistentem Serverzertifikat und prüft Client-Anwendungszertifikate über eine Trustlist. `None` bleibt eine explizite lokale Testeinstellung. PDI-verschlüsselte Passwörter oder externe Umgebungsvariablen werden unterstützt; sichere Endpoints haben keinen unverschlüsselten Fallback.
- `0.9.3-SNAPSHOT`: Ein NoSecurity-Discovery-Endpoint ermöglicht OPC-UA-Endpoint-Ermittlung, ohne Variablenzugriff freizugeben. Regressionen prüfen erfolgreiche Anmeldung und Lesen sowie Ablehnung eines falschen Passworts.
- `0.9.2-SNAPSHOT`: Leere Startwerte im OPC-UA-Server-Step erhalten einen passenden typisierten Anfangswert (z. B. `0` für `Int32`/`Int64`). Dadurch kann ein numerischer Server-Knoten starten, bevor die erste Read-Zeile eintrifft. Die Read-zu-Server-Regression prüft außerdem, dass auch das Textfeld `value` als `Int32` konvertiert und veröffentlicht wird.
- `0.9.2-SNAPSHOT`: Der Server-Step kann die fest ausgewählten NodeIds eines OPC-UA-Read-Steps importieren. Er fragt die Quelltypen direkt am OPC-UA-Server ab und richtet das Mapping auf `node_id` und `value_native` ein. Vorhandene Zuordnungen bleiben erhalten; dieselbe Quell-NodeId aktualisiert Datentyp und Anzeigename. Dynamische NodeIds aus Eingangszeilen bleiben manuell zu konfigurieren.
- `0.9.1-SNAPSHOT`: Die Datentyp-Auswahlliste im OPC-UA-Server-Step schließt den Tabelleneditor nicht mehr beim Öffnen des Drop-downs. Die Spoon-Step-Beschreibung und Dialogtitel zeigen den Stand 0.9.1.

- `0.9.0-SNAPSHOT`: Server-Step kann Read-Zeilen anhand der eingehenden NodeId genau einer veröffentlichten Variablen zuordnen. Der Dialog schlägt Schemafelder des Vorgänger-Steps für NodeId- und Wertzuordnung vor; die Read-Preview zeigt Anzeigename und technischen Feldnamen zusammen. Pan-Regressionen prüfen sowohl mehrere Source-NodeIds mit getrennten Zielwerten als auch den laufenden Gateway-Pfad `OPC UA Read → OPC UA Server` gegen den Testsimulator.

- `0.8.0-SNAPSHOT`: erster `OPC UA Server`-Step im bestehenden Plugin. Er stellt eine explizit konfigurierte Variablenliste in einem eigenen Namespace lesbar bereit, nimmt typisierte Startwerte an und aktualisiert zugeordnete Knoten aus PDI-Eingangszeilen. Das erste Sicherheitsprofil ist bewusst auf `None`/anonym begrenzt und standardmäßig an Loopback gebunden; sichere Endpoints und Zertifikatsverwaltung bleiben offene Folgearbeit. 43 Unit-/Regressionstests bestehen; ein Pan-Smoke-Test bestätigt Variablen-Update aus Eingangszeilen sowie Browse/Read durch einen externen Client.

- Entwicklungsstand `0.7.0-SNAPSHOT`: Der Write-Step bietet Browse mit Einzelknotenauswahl, eine manuelle Einzelwert-Schreibweise und weiterhin zeilenbasierte Eingabefelder. Gebrowste NodeIds werden mit Namespace-URI gespeichert. Die Verbindung nutzt die Write-Sicherheitseinstellungen und liefert dieselbe strukturierte Diagnose wie der Read-Browser. Legacy-KTRs ohne `writeMode` bleiben im Eingangszeilenmodus.

- Entwicklungsstand `0.6.1-SNAPSHOT`: Secure-Mode-Testserver veröffentlicht dieselbe Application-URI, die im URI-SAN seines Serverzertifikats steht. Die `Bad_CertificateUriInvalid`-Diagnose unterscheidet jetzt URI-Abweichungen auf Client- und Serverseite. Der Write-Pan-Runner kann optional mit einem explizit vertrauten Serverzertifikat statt Trust-All prüfen.

- Entwicklungsstand `0.6.0-SNAPSHOT`: Der Write-Step liest den OPC-UA-Datentyp aus einem Eingabefeld je Zeile. Damit können ein einziger Grid-/CSV-Step und ein einziger Writer unterschiedliche NodeIds, Werte und Typen liefern. Unterstützte Typen stehen als Dialoghinweis; die Werte werden ohne Beachtung der Groß-/Kleinschreibung streng validiert. Der Writer hat ein eigenes Icon.

- Korrektur in `0.5.1-SNAPSHOT`: Die statische Namespace-URI im Read-Step ist standardmäßig leer. Ein neutrales Beispiel wird nur als Dialoghinweis angezeigt und nicht gespeichert; beim erneuten Laden bleibt ein leerer Wert leer. Bei leerem Feld müssen NodeIds vollständig mit `ns=` oder `nsu=` angegeben sein.

- Entwicklungsstand `0.5.0-SNAPSHOT`: erster separater `OPC UA Write`-Step als Zwischenstand des lokalen Feature-Branches.

- Entwicklungsstand `0.4.0-SNAPSHOT`: Browse-Suche nach Variablennamen oder NodeId unter `Objects`, Mehrfachauswahl für die NodeId-Liste, Einzel-Auswahl für Trigger-Browse, höhere Step-Dialoghöhe und korrigierter Pipe-Trenner im `nsu`-Beispiel.
- Entwicklungsstand `0.4.1-SNAPSHOT`: Browse-Suche zeigt Treffer während des Scans an, zählt geprüfte Knoten laufend und kann abgebrochen werden. `*` und `?` dienen als einfache Wildcards; alle anderen Suchzeichen bleiben wörtlich.
- Entwicklungsstand `0.4.2-SNAPSHOT`: Browse-Suche verwendet einfache, nicht zwischen Groß- und Kleinschreibung unterscheidende Teiltextsuche. Die vorläufige `*`-/`?`-Wildcard-Auswertung wurde entfernt; optionale Mustersuche bleibt vorgemerkt.
- Entwicklungsstand `0.3.1-SNAPSHOT`: NodeIds akzeptieren vollständige `ns=<Index>;...`- und `nsu=<URI>;...`-Adressen. Dynamische Eingangszeilen können die Namespace-Angabe in der NodeId tragen oder optional ein Namespace-Feld als URI (bevorzugt) beziehungsweise Index liefern.
- Entwicklungsstand `0.3.1-SNAPSHOT`: Optionale Checkbox für Sammel-Lesen; bei normalem Lesen und Polling können alle ausgewählten NodeIds in einem OPC-UA-Read-Serviceaufruf pro Durchlauf gelesen und weiterhin als einzelne PDI-Zeilen ausgegeben werden. Trigger-Snapshots verwenden bereits Sammel-Lesen.
- Entwicklungsstand `0.3.0-SNAPSHOT`: NodeIds und Namespace-URIs können jetzt als Feldpaar pro eingehender PDI-Zeile geliefert werden. Alle Eingangszeilen bleiben im Ergebnis erhalten; OPC-UA-Ausgabefelder tragen im dynamischen Modus das Präfix `opcua_`. Polling und Trigger-Snapshots lesen jeweils den vollständigen eingehenden Knotensatz.
- JUnit- und Pan-Regressionsprüfungen decken Feldauflösung, Fehler bei fehlenden Adresswerten, pass-through-Kontext und typisierte OPC-UA-Ausgabe dynamischer NodeIds ab.
- Entwicklungsstand `0.2.0-SNAPSHOT`: Bei Transport-/Sessionausfällen versucht der Step mit exponentiellem Backoff bis zur Wiederverbindung weiterzulaufen. Eine neu erstellte Trigger-Subscription meldet ausdrücklich, dass Ereignisse während der Unterbrechung fehlen können. Neue `value_native`, `value_type` und `source_time` Felder ergänzen die bisherigen Textfelder, damit gemischte Werte und Zeitstempel typisiert nutzbar sind.
- JUnit-Regressionsprüfungen decken unsigned Werte ohne Werteverlust, Datum/Binär-/Array-Abbildung, das stabile PDI-Zeilenschema sowie Wiederverbindungsentscheidung und Backoff ab. Pan-KTR-Regressionen prüfen die neuen Felder; eine kontrollierte Linux-Pan-Probe hat einen Serverausfall, die Wiederherstellung von Session und Subscription sowie die Datenlückenmeldung bestätigt.
- Stand `0.1.1-SNAPSHOT`: korrigierte die Transport-Endpoint-Auswahl für angekündigte Hostnamen mit Unterstrich bei konfiguriertem IP-Endpoint. Der Nutzer bestätigte, dass die IP-Auflösung auf dem Zielsystem jetzt funktioniert.
- Trust-All-Checkbox im Security-Register nach oben verschoben und mit einem eindeutigen Label versehen.
- Regressionstests für IPv4-/IPv6-Endpoint-Korrektur, DNS-Verhalten und PDI-Boolean-Werte ergänzt.
- Sicherheitsdialog um ausdrücklich bestätigtes Trust-All für kontrollierte Tests und Legacy-Policy `Basic128Rsa15` mit Warnung ergänzt.
- Verbindungsfehler zeigen bereinigte Ursachenkette, Endpoint-Auflösung und Transport-URL. Bei einer eingegebenen IP wird ein abweichender vom Server angekündigter Hostname für die gewählte Verbindung ersetzt.
- Windows-Build und Installation ergänzt; Maven-Builds führen JUnit-Regressionstests plattformübergreifend aus.
- Gemeinsame Pan-KTR-Suite um Windows-Runner für `pan.bat` ergänzt. Endpoint-Overrides ermöglichen den Test mit lokalen oder über WSL erreichbaren Simulatoren.

## 0.1.0 — 2026-12-01

Erste versionierte Veröffentlichung des OPC-UA-Read-Steps für PDI CE 9.4.0.0-343 und Java 11.

- Einmaliges Lesen und zeitgesteuertes Polling mit endlicher oder unbegrenzter Anzahl.
- Optionale Milo-Subscription mit Trigger-Node, absolutem Deadband und Snapshot-Lesen der ausgewählten Datenknoten.
- `capture_id` gruppiert die Ausgabezeilen eines Polling-Zyklus oder einer Trigger-Aufnahme.
- Browse, Preview, OPC-UA-Benutzeranmeldung sowie sichere Policies und Zertifikatsprüfung.
- Passwortspeicher als PDI-`Encrypted`-Wert oder Umgebungsvariablen-Referenz.
- Ausführbare PDI-KTR-Fixtures, JUnit-Tests und Pan-Regressionen.

Prüfung: Java-11-Build mit 6 erfolgreichen Unit-/Regressionstests; beide opt-in Milo-Integrationstests und alle fünf Pan-Szenarien gegen den Simulator bestanden. Der Build und die Spoon-Prüfung erfolgten unter Linux mit PDI 9.4.0.0-343. Windows-Buildskripte und ein vollständiger Windows-Spoon-Lauf sind noch nicht validiert.

SHA-256 des Release-ZIPs: `db35c926a25167299396e874968a5e37438e894f4cbf89ee681e32977f61d090`.
