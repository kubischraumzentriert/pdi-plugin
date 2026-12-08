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

## Sicherheit und Anmeldung

Neue Steps starten mit `Basic256Sha256` und `SignAndEncrypt`. Sichere Policies erfordern Benutzername und Passwort. Alternativ sind `Sign` und die Policies `Aes128_Sha256_RsaOaep` sowie `Aes256_Sha256_RsaPss` auswählbar. `None` schaltet die OPC-UA-Transportverschlüsselung ab und ist nur für lokale Tests vorgesehen. Der sichere Standard wird bei ungültigen Sicherheitsangaben nicht abgeschwächt.

Bei `Security policy = None` und `Message security mode = None` läuft der Server standardmäßig anonym und **ohne eigene Zertifikatsidentität**. Dabei werden weder `server.der`/`server.pk8` noch eine Client-Trustlist benötigt oder angelegt. Optional kann **Username/Password bei Policy None erlauben (Passwort unverschlüsselt)** aktiviert werden. Diese Anmeldung authentifiziert den Benutzer, überträgt das Passwort bei `None` aber unverschlüsselt. Verwende sie nur lokal oder innerhalb eines anderweitig verschlüsselten, vertrauenswürdigen VPNs; der Server-Step protokolliert dafür eine Warnung. `Sign` und `SignAndEncrypt` benötigen weiterhin Zertifikate und Client-Trust. Die Login-Checkbox schaltet den Zertifikatsaustausch bei sicheren Policies nicht ab.

Das Passwortfeld ist maskiert. **PDI Encrypted** nutzt das reversible PDI-Format; die Transformation enthält keine Klartextkopie. Für produktive Deployments kann als Passwortreferenz zum Beispiel `${OPCUA_SERVER_PASSWORD}` eingetragen werden. Der Pan-Prozess muss die Variable aus dem geschützten Deployment-Speicher in seiner Prozessumgebung erhalten. Geheimnisse gehören weder in KTR/Git noch in Pan-Kommandozeilenargumente.

Beim ersten sicheren Start legt der Server seine dauerhafte Identität unter `${KETTLE_HOME}/opcua-server` ab; ist `KETTLE_HOME` nicht gesetzt, gilt `~/.pentaho/opcua-server`. `server.der` ist das öffentliche Serverzertifikat, `server.pk8` der private RSA-Schlüssel. Der private Schlüssel erhält auf POSIX-Systemen Dateirechte `0600`; das Windows-Dateisystem muss den Ordnerzugriff passend beschränken. Die Zertifikatsdatei muss auf den OPC-UA-Clients als vertrauenswürdig eingerichtet werden. Auf PDI Read/Write wähle dazu `server.der` im Feld **Trusted server certificate**.

Eine separate Erklärung zu Zertifikatsrollen, Trustlist und lokalem Dateipfad steht in [OPC-UA-Zertifikate und Schlüssel](opcua-certificates-and-keys.md).

Im Read-/Write-Step bedeutet **Trust-All: Serverzertifikat nicht prüfen** nur, dass der Client die Serveridentität nicht validiert. Bei `Sign` oder `SignAndEncrypt` werden Zertifikate weiterhin ausgetauscht und für den sicheren Kanal verwendet. Trust-All ersetzt weder die Clientzertifikatsfreigabe in der Server-Trustlist noch schaltet es Zertifikate auf der Serverseite ab.

Der Server prüft auch das Anwendungszertifikat jedes Clients. Nur bekannte Client-Zertifikate werden angenommen. Für PDI Read/Write kopiere dessen `${KETTLE_HOME}/opcua-security/client-identity/client.der` vor dem Serverstart in `${KETTLE_HOME}/opcua-server/trust-list/trusted/certs/`. Für andere OPC-UA-Clients deren Anwendungszertifikat in denselben Trust-Ordner importieren. Ein Neustart der Transformation lädt die Trustlist erneut. Die Trust-All-Option im Client überspringt allenfalls die lokale Prüfung des Serverzertifikats; sie setzt diese serverseitige Client-Zertifikatsprüfung nicht außer Kraft.

Das Zertifikat enthält die Application-URI `urn:pentaho:pdi:opcua:server` und den beim ersten Start eingestellten angekündigten Host. Die Identität bleibt bestehen und wird nicht still ausgetauscht. Ändert sich der angekündigte Host, meldet der Step, dass Zertifikat und Endpoint nicht mehr zusammenpassen. Für die Rotation ein neues, zugriffsgeschütztes Verzeichnis mit neuer Identität verwenden und das neue öffentliche Zertifikat auf den Clients erneut freigeben. Die Clients verbinden sich mit dem sicheren Basis-Endpoint; ein separater anonymer `/discovery`-Endpoint liefert nur Discovery-Metadaten. Die veröffentlichten Variablen sind dort nicht lesbar.

Der einzelne konfigurierte Account schützt den gesamten lesbaren Adressraum; es gibt derzeit keine Rollen oder getrennten Rechte pro Variable. Der Step veröffentlicht ausschließlich lesbare Variablen. Binde ihn nur an ein erreichbares Interface, wenn Firewall und Client-Trustlist passend eingerichtet sind.

### Lokaler Testmodus mit `SecurityPolicy=None`

Für die versionierten lokalen Testtransformationen kann `Security policy = None` und `Message security mode = None` ausdrücklich gesetzt werden. Standardmäßig ist dieser Modus anonym. Falls die Testtransformation Benutzeranmeldung benötigt, aktiviere **Username/Password bei Policy None erlauben (Passwort unverschlüsselt)**. Verwende den Modus ausschließlich auf Loopback oder innerhalb eines anderweitig verschlüsselten, vertrauenswürdigen VPNs; nicht auf produktiven oder nicht vertrauenswürdigen Netzwerken.

Der Java-11-/Milo-0.6.16-Build und lokale Milo-Clienttests sind belegt: Die Runtime-Regression startet den Server, browsed Variablen unter `Objects → PDI`, liest Startwerte und prüft eine Aktualisierung. Der Pan-Regressionslauf lädt eine versionierte KTR mit drei Eingangszeilen für zwei Quell-NodeIds. Ein getrennter Client browsed und liest danach `Temperature=22` und `Pressure=101`; damit ist geprüft, dass die Zuordnung nicht den jeweils letzten Wert versehentlich auf alle Variablen schreibt. Unit-Tests decken außerdem Metadaten, XML-Ausgabe und typisierte Startwerte ab.

Den Pan-Regressionslauf gegen eine lokale PDI-Installation führst du nach Build und Installation des Plugin-ZIPs mit `scripts/test-pan-server.sh` aus. `PDI_HOME`, `PDI_JAVA_HOME`, `MAVEN_BIN` und optional `PDI_MAVEN_REPO` werden unterstützt. Der Pan-Versuch mit `0.9.4-SNAPSHOT` blieb während der Step-Initialisierung stehen, bevor der Testserver-Port geöffnet wurde; er bestätigt diese Änderung daher noch nicht. Manuelles Öffnen des Sicherheitsdialogs sowie Speichern/Wiederöffnen in Spoon sind ebenfalls noch offen.

Die Maven-Regression startet zusätzlich einen temporären sicheren Milo-Server mit zufällig erzeugtem Testpasswort und Clientzertifikat. Sie prüft `Basic256Sha256/SignAndEncrypt`, erfolgreiches Anmelden und Lesen sowie die Ablehnung eines falschen Passworts. Der Test vertraut das Serverzertifikat nur im isolierten Testclient ausdrücklich; er ändert keine PDI- oder Benutzerzertifikate.

Der zusätzliche End-to-End-Test **Read → Server** nutzt eine laufende anonyme Testquelle unter `OPCUA_TEST_ENDPOINT` und wird mit `scripts/test-pan-gateway.sh` gestartet. Er liest die fortlaufend wechselnde `Sequence`-Node, ordnet Read-Feld `node_id` dem veröffentlichten Knoten `Sequence` zu und prüft mit einem unabhängigen Client Browse, UInt64-Typ und laufende Aktualisierung. Die Regression verwendet ebenfalls das installierte Plugin und bricht ab, wenn dessen Version nicht zur POM passt.

Mehrere Eingangsquellen können in einen OPC-UA-Server-Step laufen. Trage ein gemeinsames Eingabefeld für die Quellenkennung (z. B. `source_id`) und das NodeId-Feld ein; jede Servervariable erhält sowohl eine Quellkennung als auch ihre Quell-NodeId. So wird eine Zeile nur einer einzelnen Zielvariablen zugeordnet. Leere Werte erzeugen keinen Schreibauftrag. Siehe [Mehrquellen-Beispiel und Pan-Test](examples/opcua-multi-source-diagnostics.md) für das vollständige Format und die Diagnosen.

Die optionale Quellendiagnose veröffentlicht `LastInputAt`, `SourceState` und `Freshness` unter `Objects/Diagnose/<source_id>`. `LastInputAt` ist die Empfangszeit der Messzeile am Gateway. `SourceState` ändert sich nur über ein ausdrücklich konfiguriertes Status-Eingabefeld; ohne solches bleibt `UNKNOWN`. `Freshness` bleibt ohne Altersgrenze `UNMONITORED` und wird bei konfiguriertem Maximalalter zu `STALE`, wenn keine neue Messzeile eintrifft. Bloße Stille wird nicht als Verbindungsabbruch interpretiert; die Erreichbarkeit des Serverendpunkts ist davon unabhängig.
