# HTTP-Aufruf aus R mit PDI-Standardsteps

Dieses Beispiel bildet nur den Abrufteil des R-Skripts nach:

```text
REST Client → response_json → JSON Input → eine Zeile pro head-Eintrag
```

Es simuliert `POST /ddk/solunio` mit `Accept: application/json`, Basic Auth, den Query-Werten `method=READ_PPORDERHEAD`, `SAP-CLIENT` und `IV_GSTRP` und leerem Request-Body. Die Antwortdaten sind synthetisch. Der Simulator bindet ausschließlich an Loopback.

## Dateien

- `server.py`: HTTP-Simulator mit `valid`, `valid-changed`, `empty-head`, `invalid-json`, `missing-head` und `wrong-head` als Antwortszenarien.
- `fixtures/`: synthetische Antworten, einschließlich zweier Aufträge, einer führenden Nullfolge und eines optionalen `null`-Felds.
- `reference-fetch.R`: R-Abruf gegen den Simulator. Die Antwort wird mit `jsonlite` gelesen.
- `rest-client-to-json-input.ktr`: REST Client → Prüfung des HTTP-Status und des Array-Typs → JSON Input → JSON Output.
- `rest-content-hash-dedup.ktr`: derselbe REST-/JSON-Abruf, dann SHA-256, SQLite-Lookup und Ausgabe bislang unbekannter Inhalte.
- `state-schema.sql`: DDL für den persistenten Fingerprint-Speicher.
- `create_hash_ktr.py` und `run-hash-regression.py`: KTR-Generator und Pan-/SQLite-Regressionslauf für den Hash-Durchstich.
- `json-input-fixture.ktr`: dieselbe JSON-Validierung ohne HTTP, um die Parserfälle isoliert mit Pan prüfen zu können.
- `run-regression.py`: zufällige Testzugangsdaten, R- und Pan-Prüfungen sowie inhaltliche JSON-Assertions.

## Simulator und R-Referenz starten

In einem Terminal Testzugangsdaten nur für diese lokale Simulation erzeugen und den Server starten:

```bash
export PPORDERHEAD_TEST_USER="$(python3 -c 'import secrets; print(secrets.token_urlsafe(18))')"
export PPORDERHEAD_TEST_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_urlsafe(24))')"
python3 http-pdi-example/server.py --port 18761
```

Endpoint: `http://127.0.0.1:18761/ddk/solunio`. Der Simulator benötigt dieselben Umgebungsvariablen wie der Client. Er protokolliert nur, ob Authentifizierung vorhanden und gültig war; den Authorization-Header oder Zugangsdaten protokolliert er nie.

In einem zweiten Terminal dieselben Testvariablen exportieren oder das Terminal starten, aus dem später auch Spoon gestartet wird. Dann:

```bash
Rscript http-pdi-example/reference-fetch.R http://127.0.0.1:18761 2025-10-01 valid
Rscript http-pdi-example/reference-fetch.R http://127.0.0.1:18761 2025-10-01 missing
Rscript http-pdi-example/reference-fetch.R http://127.0.0.1:18761 2025-10-01 wrong
```

Die Startdatum-Zeichenfolge wird unverändert als `IV_GSTRP` weitergegeben. Der R-Abruf verwendet das vorhandene `curl`-Programm über `system2()` und legt dessen Auth-Konfiguration kurzzeitig mit Dateirechten `0600` ab. So kann er ohne R-Paket `curl` bzw. native libcurl-Header laufen. `jsonlite` muss installiert sein; falls es fehlt, genügt `install.packages("jsonlite")`. Dies prüft die HTTP-Form und R-seitige Verarbeitung, aber nicht `httr2`-spezifisches Verhalten.

## Transformation in Spoon

Öffne `rest-client-to-json-input.ktr`. Setze für die Ausführung:

| Parameter | Beispielwert |
|---|---|
| `PPORDERHEAD_ENDPOINT` | `http://127.0.0.1:18761` |
| `PPORDERHEAD_CLIENT` | `501` |
| `PPORDERHEAD_START` | `2025-10-01` |

Der REST Client liest Login und Passwort aus den Umgebungsvariablen `PPORDERHEAD_USER` und `PPORDERHEAD_PASSWORD`; sie stehen nicht als Klartext in der KTR und werden nicht als Kommandozeilenargumente übergeben. Starte Spoon aus einer Shell, in der diese Umgebungsvariablen gesetzt sind. Für einen echten Dienst `PPORDERHEAD_ENDPOINT` auf einen **HTTPS**-Endpoint umstellen und die Zugangsdaten über einen geschützten Speicher in die Spoon-/Pan-Umgebung geben.

Die KTR setzt `Preemptive` aus. Im tatsächlichen PDI-9.4.0.0-343-Pan-Lauf sah der Simulator die gültigen Basic-Zugangsdaten trotzdem bereits im **ersten Request**. Deshalb darf man bei diesem PDI-Build nicht von einem vorausgehenden 401-Challenge-Request ausgehen. Das unterscheidet die beobachtete Implementierung vom Pentaho-Dialogtext, der `Preemptive` als Option zum vorzeitigen Senden beschreibt.

Die REST-Antwortfelder umfassen `response_json`, `http_status`, `response_time_ms` und `response_headers`. Vor dem Parser verlangt die KTR explizit HTTP 200; andere Statuscodes brechen mit einem verständlichen Fehler ab. Danach wird geprüft, dass `head` ein JSON-Array ist. `head: []` endet erfolgreich mit null Auftragszeilen. Ungültiges JSON, fehlendes `head` oder ein `head` mit falschem Typ wird als Fehler abgebrochen, nicht in eine leere Menge umgedeutet.

Der JSON Input liefert die Felder `aufnr` (String, damit führende Nullen bleiben), `gstrp` (unveränderter String), `pgmng`, `wemng`, `pamng` und `optional_note`. Die Originalantwort wird als `response_json` bis zum JSON Input mitgeführt und im Beispieloutput zum Nachweis ausgegeben. Die ganzzahligen Konvertierungen, Auftragsfilterung und CSV-Ausgabe aus dem R-Skript sind absichtlich nicht enthalten.

Bei einem Auth-Fehler zeigt die KTR einen HTTP-Statusfehler vor dem JSON Parsing; bei gültigen Zugangsdaten liefert der Simulator 200. Der Simulator gibt auf fehlende oder falsche Zugangsdaten `401` und `WWW-Authenticate: Basic` zurück.

## Regression ausführen

Vom Repository-Root:

```bash
python3 http-pdi-example/run-regression.py
```

Der Runner startet den Simulator auf einem zufälligen Loopback-Port mit nur im Lauf erzeugten Zugangsdaten. Pan wird mit der lokalen Java-11-Installation ausgeführt. Er prüft die echte REST-KTR sowie die JSON-Szenarien `valid`, `empty-head`, `invalid-json`, `missing-head` und `wrong-head` und vergleicht den erzeugten JSON-Inhalt. Zugangsdaten liegen während Pan ausschließlich in einer temporären `kettle.properties`-Datei mit Modus `0600`; die Datei wird nach dem Lauf entfernt. Simulatorlogs enthalten nur die Auth-Präsenz- und Gültigkeits-Bools.

## Inhaltsänderungen mit SQLite erkennen

`rest-content-hash-dedup.ktr` verwendet vorhandene PDI-Schritte: REST Client, JSON Input, **Add a Checksum** mit SHA-256, Database Lookup, Filter Rows, Table Output und JSON Output. Der Fingerprint wird aus `fingerprint_scope`, `aufnr`, `gstrp`, `pgmng`, `wemng` und `pamng` gebildet. Gleiche Fingerprints werden übersprungen; neue Inhalte werden in `processed_content` gespeichert und an `changes.json` ausgegeben.

Vor dem ersten Start das Schema einmal in einer beschreibbaren, dauerhaften Datei anlegen:

```bash
sqlite3 /pfad/zum/pdi-state.sqlite < http-pdi-example/state-schema.sql
```

In Spoon `rest-content-hash-dedup.ktr` öffnen und `STATE_DB` auf genau diese SQLite-Datei setzen. Der PDI-9.4-Installation liegt bereits ein SQLite-JDBC-Treiber bei. Die Zugangsdaten kommen wie beim REST-Beispiel aus den Umgebungsvariablen `PPORDERHEAD_USER` und `PPORDERHEAD_PASSWORD`. `OUTPUT_FILE` bestimmt die JSON-Datei für neu erkannte Inhalte.

Beim allerersten Lauf werden alle gelieferten Inhalte ausgegeben und gespeichert. Weitere Läufe mit identischen relevanten Werten liefern keine Zeilen. Ändert sich etwa `wemng`, entsteht ein anderer SHA-256-Wert und die Zeile wird ausgegeben. Der Simulator hat dafür das zusätzliche Szenario `valid-changed`, das bei der ersten synthetischen Bestellung `wemng` von `4` auf `4.5` ändert.

Der Speicher ist hier ein **Register jemals verarbeiteter Inhalte**. Ohne verlässliche Datensatz-ID kann es nicht zuordnen, welcher Auftrag geändert oder gelöscht wurde. Wird ein alter Feldzustand später wiederhergestellt, wird sein schon bekannter Hash erneut unterdrückt. Gleiche Zeileninhalte werden als derselbe Inhalt behandelt. `optional_note` bleibt im Datensatz erhalten, ist in dieser Fixture aber nullable und deshalb nicht Teil des Hashes; wenn ein optionales Feld fachlich relevant ist, muss es vor dem Checksum-Schritt mit Standardsteps eindeutig normalisiert werden.

Die KTR schreibt den Hash in SQLite, bevor die JSON-Ausgabe fertiggestellt ist. SQLite und ein späteres Zielsystem teilen keine gemeinsame Transaktion; ein Fehler nach dem Datenbank-Insert kann daher dazu führen, dass ein Inhalt als verarbeitet gilt, obwohl das Ziel ihn nicht bestätigt hat. Der Durchstich belegt Filterung und persistenten Abgleich für nicht überlappende lokale Läufe, aber keine Exactly-once-Zustellung oder parallele Poller. Vor produktivem Einsatz sollte der Zielpfad und eine Wiederholungs-/Outbox-Strategie festgelegt werden.

Den Hash-Durchstich ausführen:

```bash
python3 http-pdi-example/run-hash-regression.py
```

Der Runner verwendet temporäre Zugangsdaten, eine nur für den Test angelegte SQLite-Datei und Pan mit Java 11. Er prüft: erster Abruf gibt zwei Zeilen aus, identischer Poll gibt null aus, geänderte Fixture gibt nur die eine geänderte Zeile aus, Wiederholung dieser Fixture gibt null aus; anschließend prüft er drei persistierte Hashes.

## Zuletzt geprüfter Nachweis

Der lokale Nachweis wurde mit PDI CE `9.4.0.0-343`, Pan und Java 11 gegen den Loopback-Simulator ausgeführt. R und Pan erhielten bei gültigen Zugangsdaten jeweils beim ersten Request `200`; fehlende und falsche Zugangsdaten ergaben `401` mit `WWW-Authenticate: Basic`. Für den Pan-Lauf mit `Preemptive` aus wurden die Zugangsdaten bereits im ersten Request gesendet.

Die Pan-Prüfung bestätigte zwei Auftragszeilen, `aufnr` mit führenden Nullen, das optionale `null`-Feld und den unveränderten vollständigen Antworttext in `response_json`. `head: []` ergab null Auftragszeilen. Ungültiges JSON, fehlendes oder falsch typisiertes `head` sowie HTTP-Fehler wurden als Fehler erkannt und nicht als erfolgreiche leere Ergebnismenge behandelt. Der R-Abruf prüfte die Requestform und Authentifizierungsfälle; der Pan-Runner prüfte zusätzlich die KTRs und JSON-Ausgaben inhaltlich. Das Skript bildet den `httr2`-Aufruf nicht nach, weil es das installierte `curl`-Programm verwendet.

Ein Spoon-Dialog wurde in diesem Nachweis nicht manuell bedient. Die Anleitung beschreibt daher den Spoon-Aufbau, aber behauptet keinen GUI-Test. Der echte Dienst wurde nicht kontaktiert.

Der Hash-Durchstich wurde separat mit Pan und Java 11 ausgeführt: erster Abruf **2** Zeilen, identischer Poll **0**, veränderte Fixture **1** Zeile (erste Bestellung, `wemng=4.5`), Wiederholung **0**. Der SQLite-Abgleich enthielt danach **3 verschiedene Fingerprints**. `run-hash-regression.py` vergleicht außerdem die ausgegebenen Werte und prüft das Schema inhaltlich. Spoon wurde für die Hash-KTR nicht manuell bedient.

## Abgrenzung

Der lokale Test belegt den Request gegen den synthetischen Loopback-Simulator. Er sagt nichts über den nicht erreichbaren echten Dienst, dessen TLS-Konfiguration, Firewall, Proxy oder Berechtigungen aus. Der HTTP-Simulator stellt nur diesen einen Request nach und ist kein OData- oder SAP-Server.
