# OPC-UA-Zertifikate und Schlüssel

Dieses Dokument erklärt, welche Zertifikate und privaten Schlüssel die PDI-OPC-UA-Steps verwenden und wohin sie gehören. Die entscheidende Regel lautet: **Öffentliche Zertifikate werden verteilt; private Schlüssel bleiben ausschließlich bei ihrer Anwendung.** Ein Zertifikat enthält keinen Verweis auf den privaten Schlüssel.

## Serveridentität

Beim Start des `OPC UA Server`-Steps wird eine dauerhafte Serveridentität unter `${KETTLE_HOME}/opcua-server/` angelegt. Auf dieser Entwicklungsmaschine ist `KETTLE_HOME`:

```text
/home/hackattack/Documents/Codex/2026-11-30/ich-x20/work/pdi-home
```

Damit liegen die Dateien lokal hier:

```text
work/pdi-home/opcua-server/server.der   öffentliches Serverzertifikat
work/pdi-home/opcua-server/server.pk8  privater Serverschlüssel
```

Der OPC-UA-Client (zum Beispiel PDI Read oder ein anderer Client) erhält `server.der` als vertrauenswürdiges Serverzertifikat. In PDI Read/Write wählt man die Datei im Feld **Trusted server certificate** aus. `server.pk8` wird niemals in den Client importiert oder verteilt; der Server braucht ihn, um seine Identität zu beweisen und sichere Nachrichten zu signieren beziehungsweise zu entschlüsseln.

## PDI-Clientidentität

Read und Write verwenden ihr eigenes Clientzertifikat samt privatem Schlüssel:

```text
${KETTLE_HOME}/opcua-security/client-identity/client.der   öffentliches PDI-Clientzertifikat
${KETTLE_HOME}/opcua-security/client-identity/client.pk8   privater Schlüssel des PDI-Clients
```

Der Server prüft Clientzertifikate anhand seiner Trustlist. Für die lokale Installation lautet der Ordner für freigegebene Clientzertifikate:

```text
/home/hackattack/Documents/Codex/2026-11-30/ich-x20/work/pdi-home/opcua-server/trust-list/trusted/certs/
```

In diesem Fall wurde `client.der` als `pdi-client.der` dorthin kopiert. Die Trustlist enthält also nur den öffentlichen Anteil. `client.pk8` bleibt im PDI-Clientordner und darf nicht zum Server kopiert werden.

Zertifikate, die der Server nicht kennt, können nach einem Verbindungsversuch unter folgendem Ordner auftauchen:

```text
${KETTLE_HOME}/opcua-server/trust-list/rejected/
```

Ein dort abgelegtes Zertifikat wird nicht automatisch vertraut. Um es freizugeben, den öffentlichen `.der`-Anteil gezielt nach `trusted/certs/` kopieren. Danach die Server-Transformation neu starten, damit die Trustlist erneut geladen wird.

## Was die Dateien leisten

| Datei | Enthält | Aufbewahrung |
|---|---|---|
| `server.der` | öffentlichen Schlüssel und Angaben zur Serveridentität | Darf an OPC-UA-Clients verteilt und dort als vertrauenswürdig importiert werden |
| `server.pk8` | privaten Serverschlüssel | Bleibt geschützt auf dem PDI-Server-Rechner |
| `client.der` | öffentlichen Schlüssel und Angaben zur PDI-Clientidentität | Wird in die Trustlist des OPC-UA-Servers aufgenommen |
| `client.pk8` | privaten PDI-Clients Schlüssel | Bleibt geschützt beim PDI-Client |

Der private Schlüssel passt kryptografisch zum öffentlichen Schlüssel im jeweiligen Zertifikat. Das Zertifikat zeigt aber nicht auf eine Datei und enthält den privaten Schlüssel nicht. Der OPC-UA-Sicherheitskanal nutzt Zertifikat und passenden privaten Schlüssel gemeinsam.

## Anmeldung ist getrennt von Zertifikaten

Der OPC-UA-Benutzername und das Passwort sind Anmeldedaten des Servers. Sie ersetzen weder Clientzertifikat noch privaten Schlüssel. Bei `Basic256Sha256` mit `SignAndEncrypt` müssen Sicherheitsrichtlinie, Modus, Serverzertifikat-Vertrauen, Clientzertifikat-Vertrauen und Benutzeranmeldung zusammenpassen.

Bei `Security policy=None` und `Message security mode=None` braucht der Server dagegen keine Zertifikatsidentität; `server.der`, `server.pk8` und die Client-Trustlist werden nicht erzeugt oder verwendet. Optional lässt sich Username/Password aktivieren. Dann läuft die Anmeldung ohne Zertifikatsprüfung und das Passwort wird unverschlüsselt übertragen. Die GUI und das Laufzeitlog warnen davor; diese Kombination nur lokal oder in einem anderweitig verschlüsselten VPN verwenden.

`Trust-All` betrifft nur die lokale Prüfung des Serverzertifikats durch den Client. Es fügt das PDI-Clientzertifikat nicht der Server-Trustlist hinzu und kann daher eine serverseitige Ablehnung des Clientzertifikats nicht beheben.

## Aktueller lokaler Fehlerfall

Der fehlgeschlagene Read-Browse wurde gegen `opc.tcp://127.0.0.1:4844/pdi/` ausgeführt. Der Server hatte `client.der` abgelehnt; das abgelehnte Zertifikat stimmt bytegenau mit `${KETTLE_HOME}/opcua-security/client-identity/client.der` überein. Das öffentliche Zertifikat liegt jetzt als `pdi-client.der` unter `trust-list/trusted/certs/`. Es wurde kein privater Schlüssel verschoben.

Die Trustlist wird beim Start der Server-Transformation geladen. Nach dem Kopieren der Datei muss die Server-Transformation neu gestartet und anschließend der Read-Browse erneut ausgeführt werden. Wenn der Fehler bleibt, zuerst sicherstellen, dass der Server tatsächlich mit derselben `KETTLE_HOME`-Umgebung läuft und die Datei dort unter `trusted/certs/` liegt; danach Server- und Clientzertifikat sowie Security Policy und Message Security Mode vergleichen.

Die Transformation `/home/hackattack/opcuaServer.ktr` bezieht ihre Eingangszeilen außerdem vom Read-Step auf `opc.tcp://127.0.0.1:4841/wii/`. Dieser Quellserver muss ebenfalls laufen, wenn die Gateway-Transformation ausgeführt wird. Die Transformation `/home/hackattack/OPC_Read_trans.ktr` liest den PDI-Server über einen separaten Read-Step auf Port `4844`.

Die Laufzeitdateien unter `work/pdi-home/` sind lokale Entwicklungsdaten und gehören nicht ins Git-Repository.
