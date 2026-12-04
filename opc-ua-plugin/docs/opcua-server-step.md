# OPC UA Server-Step

Der `OPC UA Server`-Step veröffentlicht Werte als Server in einem eigenen, generischen Namespace. Eine Companion-Spezifikation oder ein anderes standardisiertes Informationsmodell ist für den ersten Entwicklungsstand bewusst nicht vorausgesetzt; das kann später optional ergänzt werden.

## Variablen

Im Register **Variablen** wird jede Variable einzeln deklariert:

- **NodeId:** String-Kennung, zum Beispiel `Sequence`.
- **Anzeigename:** BrowseName und DisplayName unter dem Ordner `Objects → PDI`.
- **Datentyp:** ein unterstützter skalarer OPC-UA-Typ wie `Int32`, `Double`, `Boolean` oder `String`.
- **Eingabefeld:** optionaler Feldname eines Vorgänger-Steps.
- **Startwert:** typisierter Wert, der beim Serverstart verwendet wird. Bleibt er leer, setzt der Step einen Typ-Standardwert, etwa `0` für Ganzzahlen, `false` für Boolean oder `""` für String. Der erste Eingangswert ersetzt diesen Wert. ByteString-Textwerte werden als Base64 interpretiert; eine binäre PDI-Eingabe kann ebenfalls verwendet werden.
- **Quell-NodeId (Zeilenwert):** optionaler exakter NodeId-Wert, der bestimmt, welche Servervariable diese Eingangszeile aktualisiert.

NodeIds sind zusammen mit der konfigurierten Namespace-URI stabil. Zum Beispiel wird `Sequence` als `nsu=urn:pentaho:pdi:opcua:server;s=Sequence` adressiert. Doppelte NodeIds und ungültige Startwerte werden beim Start abgelehnt.

Das Feld **Eingehendes NodeId-Feld** aktiviert eine Zuordnung anhand der Zeile. Wähle dort zum Beispiel `node_id`; je Servervariable konfiguriere dann den exakten Quell-NodeId-Text aus dieser Spalte sowie das **Wertefeld** (bei OPC UA Read meist `value_native`). Nur die passende Servervariable wird pro Eingangszeile aktualisiert. Nicht zugeordnete Variablen behalten ihren Start- beziehungsweise letzten Wert. Ist das globale NodeId-Feld leer, bleibt der einfache Modus erhalten: jede Variable mit einem Wertefeld wird aus jeder Zeile aktualisiert. Feldvorschläge werden aus dem Vorgänger-Step gelesen; Einträge können auch manuell eingegeben werden. Unbekannte oder leere Quell-NodeIds brechen den Step mit einer erklärenden Meldung ab.

Im Register **Variablen** kannst du einen OPC-UA-Read-Step auswählen und über **Auswahl importieren** seine fest konfigurierten NodeIds übernehmen. Der Import verbindet sich mit dessen Endpoint und Sicherheitseinstellungen, liest BrowseName und OPC-UA-Datentyp direkt aus dem Server und setzt die Zuordnung auf `node_id` sowie `value_native`. Bestehende Variablen bleiben erhalten; ein bereits vorhandenes Mapping derselben Quell-NodeId erhält den aktuellen Namen und Datentyp. Prüfe danach die Ziel-NodeIds und Startwerte. NodeIds, die der Read-Step erst zur Laufzeit aus Eingangszeilen bezieht, können nicht importiert werden. Benutzerdefinierte und vom Server-Step nicht unterstützte Datentypen meldet der Import mit der betroffenen NodeId.

Die Read-Preview zeigt Anzeigename und technischen PDI-Feldnamen zusammen, zum Beispiel `NodeId (node_id)` und `Wert (value)`. Das komplette stabile Schema lautet `node_id`, `value`, `value_native`, `value_type`, `status`, `source_timestamp`, `source_time` und `capture_id`. `value` ist eine Textdarstellung und kann vom Server-Step in den konfigurierten Typ konvertiert werden; für Zahlen, Boolean, Zeit und Binärdaten ist `value_native` vorzuziehen. `value_type` nennt den zur Laufzeit gelesenen OPC-UA-Typ. Der Server-Step nutzt diese Spalte derzeit nicht automatisch zur Deklaration; die Servervariable benötigt einen festen Datentyp, bevor der erste Eingangswert eintrifft.

## Server-Lebenszyklus

Standardmäßig lauscht der Server unter `opc.tcp://127.0.0.1:4844/pdi/`. Die Bind-Adresse legt das lokale Interface fest; der angekündigte Host und der Endpoint-Pfad werden den Clients mitgeteilt. Der Server läuft während der Transformation. Nach dem Ende der Eingangszeilen bleibt er aktiv, bis die Transformation gestoppt wird. Beim regulären Stop oder Step-Fehler wird die Milo-Serverinstanz beendet.

## Sicherheit und Grenzen

Der erste Entwicklungsstand verwendet `SecurityPolicy None` mit anonymem Zugriff und veröffentlicht nur lesbare Variablen. Die Standard-Bind-Adresse `127.0.0.1` beschränkt den Test auf lokale Clients. Wird auf eine LAN-Adresse oder `0.0.0.0` gebunden, sind Werte unverschlüsselt und ohne Anmeldung erreichbar; das ist nur für ein isoliertes Testnetz geeignet. Benutzer, sichere Security Policies, Zertifikatsverwaltung und Client-Trustlist sind noch nicht implementiert.

Der Java-11-/Milo-0.6.16-Build und lokale Milo-Clienttests sind belegt: Die Runtime-Regression startet den Server, browsed Variablen unter `Objects → PDI`, liest Startwerte und prüft eine Aktualisierung. Der Pan-Regressionslauf lädt eine versionierte KTR mit drei Eingangszeilen für zwei Quell-NodeIds. Ein getrennter Client browsed und liest danach `Temperature=22` und `Pressure=101`; damit ist geprüft, dass die Zuordnung nicht den jeweils letzten Wert versehentlich auf alle Variablen schreibt. Unit-Tests decken außerdem Metadaten, XML-Ausgabe und typisierte Startwerte ab.

Den Pan-Regressionslauf gegen eine lokale PDI-Installation führst du nach Build und Installation des Plugin-ZIPs mit `scripts/test-pan-server.sh` aus. `PDI_HOME`, `PDI_JAVA_HOME`, `MAVEN_BIN` und optional `PDI_MAVEN_REPO` werden unterstützt. Manuelles Öffnen des Dialogs sowie Speichern/Wiederöffnen in Spoon sind noch nicht bestätigt.

Der zusätzliche End-to-End-Test **Read → Server** nutzt eine laufende anonyme Testquelle unter `OPCUA_TEST_ENDPOINT` und wird mit `scripts/test-pan-gateway.sh` gestartet. Er liest die fortlaufend wechselnde `Sequence`-Node, ordnet Read-Feld `node_id` dem veröffentlichten Knoten `Sequence` zu und prüft mit einem unabhängigen Client Browse, UInt64-Typ und laufende Aktualisierung. Die Regression verwendet ebenfalls das installierte Plugin und bricht ab, wenn dessen Version nicht zur POM passt.
