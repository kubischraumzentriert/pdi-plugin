# OPC-UA-Plugin-Erweiterungen

**Stand: 5. Dezember 2026**
**Status:** Sammel-Lesen und Read-Fehler-/Lückendiagnose sind umgesetzt. Weitere Punkte sind Vorschläge, keine Zusage für einen Release-Termin.

## Ziel

Das Plugin in kleinen, überprüfbaren Schritten für größere OPC-UA-Adresslisten und wiederverwendbare PDI-Jobs verbessern. Die vorhandenen Steps bleiben auf PDI ausgerichtet; Funktionen anderer Clients sind Anregungen und keine Vorgabe, deren gesamtes Modell zu übernehmen.

## Umgesetzt in `0.9.6-SNAPSHOT`: Read-Fehler- und Lückendiagnose

- `Bad`-Messwerte können optional über den nativen PDI-Fehlerpfad ausgegeben werden. `Uncertain` bleibt mit eigener Option standardmäßig im normalen Strom; `Good` läuft normal weiter. Die Einstufung verwendet OPC-UA-Statusbits.
- Optionale Lückenereignisse melden beobachtete Verbindungsunterbrechungen ohne geschätzte Verlustzahl sowie tatsächlich gezählte Trigger-Queue-Verluste. Stabile Codes und Ausgabeformat stehen in [ADR-009](../docs/adr/ADR-009-opcua-read-quality-and-gap-routing.md).
- Maven- und Linux-Pan-Regressionsnachweise sowie offene Spoon-/Windows-Prüfungen sind im [Statusanker](../opc-ua-plugin/statusanker.md) dokumentiert.

## Reihenfolge

### 1. Sammel-Lesen — umgesetzt

- Checkbox im OPC-UA-Read-Step: alle konfigurierten oder aus Eingangszeilen gepufferten NodeIds in einem OPC-UA-Read-Serviceaufruf pro Polling-Durchlauf lesen.
- Ausgabe bleibt eine PDI-Zeile je NodeId, in der ursprünglichen Reihenfolge und mit den vorhandenen Wert-, Status- und Zeitfeldern.
- Bei ausgeschalteter Checkbox bleibt das bisherige Lesen je NodeId erhalten. Trigger-Snapshots lesen bereits gesammelt; die Checkbox steuert dort nichts.
- Vor einer Laufzeitfreigabe mit mehreren NodeIds unter Pan auf Windows und Linux prüfen. Insbesondere die `MaxNodesPerRead`-Grenze entfernter Server beobachten; bei Bedarf später begrenzte Teilpakete ergänzen.

### 2. Gemeinsame Verbindungswerte über PDI-Variablen — bereits nutzbar

Der Step ersetzt PDI-Variablen zur Laufzeit in Endpoint, Namespace-URI, Security Policy/Mode, Benutzername, Passwort, Zertifikatspfad sowie Polling- und Triggerwerten. Ein Job kann Werte an untergeordnete Transformationen übergeben; PDI dokumentiert Parameter- und Variablenvererbung im [Transformation-Jobeintrag](https://docs.pentaho.com/pdia-data-integration/10.2-data-integration/pdi-job-entries-reference-overview/transformation-job-entry-cp/options-transformation-job/parameters-tab-transformation-pdi-entry). Die UI bietet die Variablenauswahl über `Strg+Leertaste`.

Eine gemeinsame Variable teilt nur den Konfigurationswert. Jeder OPC-UA-Read-Step erzeugt derzeit in `connect()` seinen eigenen Milo-Client und schließt ihn in `dispose()`; zwei Steps öffnen deshalb weiterhin zwei Sessions.

### Portable Verbindungsprofile für Pan/Edge

**Status: Idee / Bedarf offen**

**Motivation:** Dieselbe KTR soll unverändert im Labor und auf einem Edge-Gerät ohne Spoon laufen. Nur die zielabhängige Konfiguration ändert sich, etwa Endpoint, Benutzername und Pfad zum Serverzertifikat.

**Ist-Stand:** Read und Write lösen beim Ausführen Variablen für Endpoint, Security Policy, Security Mode, Benutzername, Passwort und Serverzertifikatspfad auf. Die Policy- und Mode-Dropdowns in Spoon enthalten derzeit feste Auswahlwerte und erlauben keine Variablenreferenz als freie Eingabe. `Trust-All` ist eine feste boolesche Option und soll für diesen Vorschlag nicht variabel werden. Im Verbindungscode werden leere aufgelöste Policy- und Mode-Werte als `None` interpretiert. Daher sollen Policy und Mode für den Einstieg wörtlich sicher in der KTR stehen; ein späteres Variabilisieren muss ausdrücklich prüfen, dass fehlende Werte nicht auf `None` beziehungsweise eine unverschlüsselte Verbindung zurückfallen.

**Kleinster Einstieg:** In der KTR stehen nur Variablenreferenzen für die Zielwerte:

```text
Endpoint:                ${OPCUA_ENDPOINT}
Username:                ${OPCUA_USER}
Passwort:                ${OPCUA_PASSWORD}
Serverzertifikatspfad:   ${OPCUA_CERT_PATH}
Security Policy:         Basic256Sha256
Message security mode:   SignAndEncrypt
Trust-All:               ausgeschaltet
```

Der Pan-Prozess erhält `OPCUA_PASSWORD` beim Start aus einem geschützten Speicher über seine Prozessumgebung. KTR, Git-Repository, Deployment-Paket und Kommandozeilenargumente enthalten keine echten Geheimnisse. Die konkrete sichere Bereitstellung der Umgebungsvariable ist je nach Labor- und Edge-Deployment noch festzulegen.

Benannte Profile oder variablenfähige Spoon-Dropdowns werden erst erwogen, wenn mehrere Zielgeräte tatsächlich unterschiedliche Sicherheitskonfigurationen benötigen oder dieselben Einstellungen in mehreren KTRs wiederholt werden. Ein gemeinsames Profil bedeutet keine gemeinsame OPC-UA-Session; jeder Step behält seinen eigenen Client und seine eigene Session.

**Möglicher späterer Nachweis:** Dieselbe unveränderte KTR läuft unter Pan mit zwei verschiedenen Zielkonfigurationen und liest jeweils den erwarteten Wert. Eine fehlende oder ungültige Sicherheitskonfiguration führt zu einer verständlichen Fehlermeldung und niemals zu einem unverschlüsselten Fallback. Falls Spoon-Dropdowns später Variablenreferenzen annehmen, zusätzlich Speichern und Wiederöffnen der KTR in Spoon prüfen.

**Offene Annahmen:** Pan muss die vom Deployment bereitgestellten Umgebungsvariablen an PDI weiterreichen; das ist für die Zielplattformen noch zu verifizieren. Außerdem ist vor einem späteren variablen Policy-/Mode-UI festzulegen, wie leere oder nicht aufgelöste Werte sicher abgewiesen werden.

### 3. Browse und Beispiele

- Browse-Suche/Filter, Auswahl mehrerer Variablen sowie Anzeige von Datentyp und Zugriffsinformationen untersuchen. Die Browse-Liste soll kompakt bleiben; übernommene NodeIds bleiben URI-basiert.
- Die aktuelle Browse-Suche findet bereits case-insensitive Teiltexte. Wildcard-/Mustersuche (`*`, `?`) bleibt als spätere Option vorgemerkt, falls konkrete Suchfälle zeigen, dass Teiltextsuche nicht ausreicht.
- KTR-Beispiele für einmaliges Lesen, dynamische NodeIds, Sammel-Lesen, Polling und Trigger mit dem mitgelieferten Simulator bereitstellen.

### 4. Eigener OPC-UA-Write-Step

Schreiben als separaten Step mit explizitem PDI-/OPC-UA-Datentyp, Statusausgabe und strengem Fehlerverhalten untersuchen. Sammel-Schreiben erst nach einem sicheren Einzel-Write-Ablauf hinzufügen.

### 5. Weitere Client-Funktionen

- OPC-UA-Methoden aufrufen.
- Events und Alarme abonnieren.
- Historische Werte mit `HistoryRead` lesen.
- Geteilte OPC-UA-Sessions nur dann entwerfen, wenn Verbindungslast oder Serverlimits den Bedarf belegen. Dafür wären Schlüsselung nach vollständiger Security-Konfiguration, Nebenläufigkeit, Trigger-Subscriptions, Wiederverbindung und ein verlässlicher PDI-Lebenszyklus nötig; Variablen allein lösen diese Probleme nicht.

## Referenzen

- [node-red-contrib-opcua](https://github.com/mikakaraila/node-red-contrib-opcua): Read/Write, Subscribe, Browse, `readmultiple`, `writemultiple`, Events, Methoden und History.
- [node-red-contrib-opcua-suite](https://github.com/blanpa/node-red-contrib-opcua-suite): gemeinsame Endpoint-Konfiguration, Batch-Zugriffe, Wiederverbindung, Browser, Methoden und History.
- [Pentaho: Variablen](https://docs.pentaho.com/pdia-data-integration/9.3-data-integration/data-integration-perspective-in-the-pdi-client/advanced-topics-pdi-perspective/pdi-run-modifiers/variables/kettle-variables): Kettle-Variablen in Job- und Transformationskontexten.

Die Projekt-Repositories dienen als Funktionsreferenz. Ihre Implementierung und Lizenz werden nicht in dieses Plugin übernommen.
