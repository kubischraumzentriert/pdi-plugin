# ADR-002: Podman-Simulator unter WSL mit anonymem Lesezugriff

- Status: Proposed
- Datum: 2026-12-01

## Kontext

Der PDI-Plugin-Test benötigt einen OPC-UA-Server ohne Wii-Hardware oder PostgreSQL. Die Python-Anwendung bringt eine synthetische Datenquelle mit. Für den Windows-Rechner läuft Podman in WSL 2. Die WSL-Portweiterleitung auf Windows-`127.0.0.1` ist in der aktuellen Umgebung nicht aktiv; Windows erreicht den veröffentlichten Containerport über die aktuelle IP der WSL-Distribution.

Der vorhandene anonyme `NoSecurity`-Server hatte einen eigenen UserManager, während asyncua seine Standard-Rollenregel für `Anonymous` ohne Lese-/Browse-Dienste definiert. Dadurch konnte ein Client verbinden, aber keine Node lesen.

## Entscheidung

Vorgeschlagen wird, den lokalen Simulator mit einem Podman-Container unter WSL bereitzustellen. Der Container bindet an `0.0.0.0:4841`; Podman veröffentlicht TCP-Port 4841. Windows-Clients nutzen `opc.tcp://<aktuelle-wsl-ip>:4841/wii/`.

Für das lokale `NoSecurity`-Profil darf `Anonymous` die OPC-UA-Dienste für Session, Browse, Read und Subscriptions verwenden. `WriteRequest` und `CallRequest` bleiben für anonyme Clients gesperrt. Authentifizierte Benutzer behalten die vorhandene User-Rolle. Das Containerimage verwendet asyncua 1.1.8, passend zur dokumentierten lokalen Simulatorumgebung.

## Betrachtete Alternativen

- Simulator direkt auf Windows mit Python und `uv` starten: möglich, benötigt aber eine separate Windows-Python-Umgebung.
- Container mit Docker: nicht gewählt, weil der Nutzer Podman in WSL bereits verwendet.
- Alle anonymen Zugriffe über die Standardrolle zulassen: verworfen, weil asyncua diese Rolle standardmäßig nicht für Lesezugriff freigibt.
- Anonyme Sessions pauschal zur Admin-Rolle machen: verworfen, weil dies unnötige Schreib- und Verwaltungsrechte gäbe.

## Konsequenzen

- Der Simulator lässt sich lokal reproduzierbar aus dem Repository bauen und starten; das benannte Podman-Volume bewahrt eine gegebenenfalls erzeugte Serveridentität.
- Die WSL-IP kann sich nach Neustarts ändern und muss vor einer Spoon-Verbindung neu abgefragt werden.
- `NoSecurity` schützt weder Vertraulichkeit noch Nachrichtenintegrität. Das Profil ist nur für lokale Tests geeignet und darf nicht öffentlich weitergeleitet werden.
- Dieses ADR ist Proposed; die Umsetzung und ein erfolgreicher Client-Read allein ändern seinen Status nicht.

## Verteidigung und Evidence

- `Containerfile`, `config.podman.toml` und `constraints.podman.txt` halten Image, Bind-Adresse, Testprofil und asyncua-Version im Repository fest.
- Am 1. Dezember 2026 wurde das Image mit Podman 4.9.3 unter Ubuntu/WSL gebaut und gestartet. Windows-TCP-Verbindung zur WSL-IP auf Port 4841 war erfolgreich.
- Ein asyncua-1.1.8-Client im Container löste die Namespace-URI zu Index 2 auf und las `Sequence=189`. Ein isolierter asyncua-1.1.8-Client unter Windows erreichte den Server über die aktuelle WSL-IP, löste ebenfalls die Namespace-URI auf und las `Sequence=1928`. Das belegt einen Windows-OPC-UA-Read, aber keinen Spoon-Lauf.
- Nutzer bestätigte am 1. Dezember 2026 den Zugriff aus Spoon über die WSL-IP und meldete eine erfolgreiche Windows-Transformation: OPC-UA-Daten wurden empfangen und in eine JSON-Datei geschrieben. Konkrete NodeIds und Statuswerte wurden nicht übermittelt.
- Die Windows-Loopback-Adresse `127.0.0.1:4841` war in dieser Sitzung nicht erreichbar; die dynamische WSL-IP war erreichbar.
