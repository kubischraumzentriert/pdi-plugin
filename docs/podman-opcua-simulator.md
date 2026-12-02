# OPC-UA-Simulator mit Podman unter Windows/WSL

Der Simulator läuft in einem Podman-Container unter WSL. Port 4841 wird auf der WSL-IP veröffentlicht; Spoon verbindet sich über `opc.tcp://<WSL-IP>:4841/wii/`.

Der Container verwendet ausschließlich die synthetische Datenquelle. Wii-Hardware, PostgreSQL, Administratorrechte im Container und Zugangsdaten sind nicht erforderlich. Das Entwicklungsprofil ist anonym und verwendet `NoSecurity`; es ist für lokale Tests vorgesehen.

## Voraussetzungen

- WSL 2 mit einer Linux-Distribution
- Podman in der WSL-Distribution
- Netzwerkzugriff für den ersten Image-Build (Python-Basisimage und Python-Abhängigkeiten)

## Bauen und starten

In der WSL-Shell ins Verzeichnis `opc-ua-server/` des geklonten Repositories wechseln. Den Platzhalter durch den lokalen Repository-Pfad ersetzen:

```sh
cd /mnt/c/PFAD/ZUM/REPOSITORY/opc-ua-server
```

Für andere Installationsorte den Pfad entsprechend anpassen. Image bauen und Container starten:

```sh
podman build -t localhost/pdi-opcua-simulator:dev -f Containerfile .
podman run -d --name pdi-opcua-simulator \
  --publish 4841:4841 \
  --volume pdi-opcua-certs:/app/opcua-certs \
  localhost/pdi-opcua-simulator:dev
```

Das benannte Volume `pdi-opcua-certs` bewahrt Serveridentität und privaten Schlüssel über das Entfernen und Neuerstellen des Containers hinweg. Im aktuellen anonymen `NoSecurity`-Profil wird kein Zertifikat erzeugt; das Volume ist für spätere lokale Security-Tests vorbereitet.

## Verbindung und Kontrolle

Die WSL-IP in der Windows-PowerShell abfragen:

```powershell
(wsl.exe -d Ubuntu --exec hostname -I).Trim().Split(' ')[0]
```

In Spoon als Endpoint die angezeigte IP einsetzen:

```text
opc.tcp://<WSL-IP>:4841/wii/
```

Die WSL-IP kann sich nach einem WSL-Neustart ändern. Wenn der Port nicht über Windows-`127.0.0.1` erreichbar ist, verwende die aktuelle WSL-IP. In der hier geprüften Konfiguration war nur die WSL-IP erreichbar.

Namespace-URI:

```text
urn:raspberry:wii-remote-adapter
```

Der Simulator veröffentlicht unter anderem die Node `Sequence` sowie `AccelX`, `AccelY`, `AccelZ`, `RawX`, `RawY`, `RawZ`, `CapturedAt` und `Connected`.

Containerstatus und Serverlog in WSL prüfen:

```sh
podman ps --filter name=pdi-opcua-simulator
podman logs --follow pdi-opcua-simulator
```

Auf Windows lassen sich WSL-IP ermitteln und Portfreigabe prüfen:

```powershell
$wslIp = (wsl.exe -d Ubuntu --exec hostname -I).Trim().Split(' ')[0]
Test-NetConnection $wslIp -Port 4841
```

Falls die Verbindung nicht zustande kommt, zuerst kontrollieren, dass WSL 2 läuft, der Container aktiv ist, die WSL-IP aktuell ist und Port 4841 nicht schon durch einen anderen Prozess belegt wird.

Am 1. Dezember 2026 wurde die OPC-UA-Verbindung aus einer isolierten Windows-Python-Umgebung mit asyncua 1.1.8 über die WSL-IP geprüft: Namespace-URI aufgelöst, Node `Sequence` gelesen. Der Nutzer bestätigte anschließend eine Windows-Transformation, die OPC-UA-Daten empfing und in eine JSON-Datei schrieb.

## Sicheres Testprofil mit Benutzername und Passwort

Das Standardprofil bleibt anonym mit `NoSecurity`. Für einen kontrollierten Verbindungstest kann ein lokales, nicht versioniertes Profil verwendet werden. Es nutzt `Basic256Sha256_SignAndEncrypt`, schaltet anonyme Anmeldung aus und lädt Zertifikat sowie privaten Schlüssel aus dem benannten Volume `pdi-opcua-certs`.

Lege im ignorierten Verzeichnis `work/` eine Kopie der Podman-Konfiguration an und setze darin unter `[opcua]`:

```toml
security_policies = ["Basic256Sha256_SignAndEncrypt"]
allow_anonymous = false
certificate_path = "opcua-certs/server.der"
private_key_path = "opcua-certs/server-key.pem"
```

Den Pfad der lokalen Datei für WSL in einen absoluten `/mnt/<laufwerk>/...`-Pfad umwandeln. Dann den bisherigen anonymen Container für einen einfachen Rückweg umbenennen und den sicheren Container starten:

```sh
podman stop pdi-opcua-simulator
podman rename pdi-opcua-simulator pdi-opcua-simulator-anon

export OPCUA_TEST_USERNAME=pdi-test
read -rsp 'Simulator test password: ' OPCUA_TEST_PASSWORD
export OPCUA_TEST_PASSWORD
echo

podman run -d --name pdi-opcua-simulator \
  --publish 4841:4841 \
  --volume pdi-opcua-certs:/app/opcua-certs \
  --volume /mnt/c/PFAD/ZUM/REPOSITORY/work/opcua-secure-test.toml:/app/config.toml:ro \
  --env OPCUA_TEST_USERNAME \
  --env OPCUA_TEST_PASSWORD \
  localhost/pdi-opcua-simulator:dev

unset OPCUA_TEST_USERNAME OPCUA_TEST_PASSWORD
podman logs --tail 30 pdi-opcua-simulator
```

Nur temporäre Testdaten verwenden: Podman speichert die gesetzten Umgebungsvariablen in der Containerkonfiguration. Kennwörter nicht in TOML-Dateien, Git oder Shell-Skripte schreiben. Der Simulator akzeptiert Clientzertifikate ohne Vertrauensprüfung; das ist ausschließlich für diese isolierte Testsituation gedacht.

In Spoon den Endpoint mit der aktuellen WSL-IP, `Basic256Sha256`, `SignAndEncrypt`, Benutzername `pdi-test` und das im Startvorgang gesetzte Kennwort verwenden. Für den selbstsignierten Server ist die Plugin-Option **Trust-All** nötig; sie überspringt die Serverzertifikatsprüfung und bleibt auf lokale Tests beschränkt. Der Simulator kann mehrere OPC-UA-Client-Sessions parallel bedienen.

Beim ersten sicheren Start erzeugt asyncua ein Serverzertifikat im benannten Volume. Für die spätere Verwendung ohne Trust-All müssen Application-URI und erreichbarer Hostname/IP in Zertifikat und Serverkonfiguration abgestimmt sein. Die hier geprüfte Simulation protokolliert dazu Warnungen, konnte mit Trust-All aber erfolgreich browsen.

Zum Rückweg auf den anonymen Container:

```sh
podman stop pdi-opcua-simulator
podman rename pdi-opcua-simulator pdi-opcua-simulator-secure
podman rename pdi-opcua-simulator-anon pdi-opcua-simulator
podman start pdi-opcua-simulator
```

## Stoppen und aktualisieren

Server temporär stoppen und wieder starten:

```sh
podman stop pdi-opcua-simulator
podman start pdi-opcua-simulator
```

Nach Code- oder Konfigurationsänderungen den Container neu erstellen:

```sh
podman rm --force pdi-opcua-simulator
podman build -t localhost/pdi-opcua-simulator:dev -f Containerfile .
podman run -d --name pdi-opcua-simulator \
  --publish 4841:4841 \
  --volume pdi-opcua-certs:/app/opcua-certs \
  localhost/pdi-opcua-simulator:dev
```

Das benannte Zertifikatsvolume bleibt dabei erhalten. Um den Container samt gespeicherter Testidentität vollständig zu entfernen:

```sh
podman rm --force pdi-opcua-simulator
podman volume rm pdi-opcua-certs
```

## Sicherheitsgrenze

Der Standardcontainer ist ein lokaler Testserver mit anonymem Browse-/Lesezugriff und `NoSecurity`; OPC-UA-Schreib- und Methodenaufrufe werden abgewiesen. Nicht in ein öffentliches oder untrusted Netzwerk weiterleiten. Für Tests mit `SignAndEncrypt` müssen Serverpolicy, Benutzerumgebung, dauerhaftes Zertifikatsvolume und die im Plugin ausgewählte Serverzertifikatsdatei zusammenpassen. Die Zertifikatsdatei liegt dann im Podman-Volume; der Containerzugriff allein stellt sie nicht automatisch PDI zur Verfügung. Security-Tests separat nach [README.md](../opc-ua-server/README.md) einrichten.
