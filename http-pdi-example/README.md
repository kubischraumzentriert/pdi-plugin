# HTTP-Aufruf aus R mit PDI-Standardsteps

Dieses Beispiel bildet nur den Abrufteil des R-Skripts nach:

```text
REST Client → response_json → JSON Input → eine Zeile pro head-Eintrag
```

Es simuliert `POST /ddk/solunio` mit `Accept: application/json`, Basic Auth, den Query-Werten `method=READ_PPORDERHEAD`, `SAP-CLIENT` und `IV_GSTRP` und leerem Request-Body. Die Antwortdaten sind synthetisch. Der Simulator bindet ausschließlich an Loopback.

## Dateien

- `server.py`: HTTP-Simulator mit `valid`, `empty-head`, `invalid-json`, `missing-head` und `wrong-head` als Antwortszenarien.
- `fixtures/`: synthetische Antworten, einschließlich zweier Aufträge, einer führenden Nullfolge und eines optionalen `null`-Felds.
- `reference-fetch.R`: R-Abruf gegen den Simulator. Die Antwort wird mit `jsonlite` gelesen.
- `rest-client-to-json-input.ktr`: REST Client → Prüfung des HTTP-Status und des Array-Typs → JSON Input → JSON Output.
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

## Zuletzt geprüfter Nachweis

Der lokale Nachweis wurde mit PDI CE `9.4.0.0-343`, Pan und Java 11 gegen den Loopback-Simulator ausgeführt. R und Pan erhielten bei gültigen Zugangsdaten jeweils beim ersten Request `200`; fehlende und falsche Zugangsdaten ergaben `401` mit `WWW-Authenticate: Basic`. Für den Pan-Lauf mit `Preemptive` aus wurden die Zugangsdaten bereits im ersten Request gesendet.

Die Pan-Prüfung bestätigte zwei Auftragszeilen, `aufnr` mit führenden Nullen, das optionale `null`-Feld und den unveränderten vollständigen Antworttext in `response_json`. `head: []` ergab null Auftragszeilen. Ungültiges JSON, fehlendes oder falsch typisiertes `head` sowie HTTP-Fehler wurden als Fehler erkannt und nicht als erfolgreiche leere Ergebnismenge behandelt. Der R-Abruf prüfte die Requestform und Authentifizierungsfälle; der Pan-Runner prüfte zusätzlich die KTRs und JSON-Ausgaben inhaltlich. Das Skript bildet den `httr2`-Aufruf nicht nach, weil es das installierte `curl`-Programm verwendet.

Ein Spoon-Dialog wurde in diesem Nachweis nicht manuell bedient. Die Anleitung beschreibt daher den Spoon-Aufbau, aber behauptet keinen GUI-Test. Der echte Dienst wurde nicht kontaktiert.

## Abgrenzung

Der lokale Test belegt den Request gegen den synthetischen Loopback-Simulator. Er sagt nichts über den nicht erreichbaren echten Dienst, dessen TLS-Konfiguration, Firewall, Proxy oder Berechtigungen aus. Der HTTP-Simulator stellt nur diesen einen Request nach und ist kein OData- oder SAP-Server.
