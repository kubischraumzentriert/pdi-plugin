# Planung und Ideen

Dieses Verzeichnis sammelt mögliche Vorhaben, bevor sie als verbindliche Architekturentscheidung oder Implementierungsauftrag gelten.

## Regeln

- Ein Plan beginnt als Idee/Erkundung und wird erst nach Prüfung der offenen Fragen zum umsetzbaren Vorhaben.
- Vermutungen werden als Hypothesen gekennzeichnet; Fehlerursachen gelten erst nach reproduzierbarem Nachweis als bestätigt.
- Keine echten Zugangsdaten, privaten Schlüssel, produktiven URLs oder vertraulichen Nutzdaten in Planungsdokumente aufnehmen. Beispiele bereinigen oder durch synthetische Werte ersetzen.
- Dauerhafte technische Entscheidungen kommen nach der Erkundung in ein ADR. Geplante und umgesetzte Funktionen nicht mit dem bestätigten Projektstatus vermischen.

## Pläne

- [OData-Input für PDI](odata-plugin.md): prüfen, warum der vorhandene REST Client mit einem konkreten OData-Service nicht funktioniert und ob dafür ein eigenständiger Input-Step sinnvoll ist.
- [Modbus-Input für PDI](modbus-plugin.md): Anforderungen der Anlage und Modbus-Variante klären; QModbusExplorer und OpenModScan als Konzept- und Bedienungsreferenzen prüfen.
- [OPC-UA-Plugin-Erweiterungen](opcua-plugin-improvements.md): Sammel-Lesen umsetzen und weitere Client-Funktionen nach Nutzen priorisieren; PDI-Variablen für gemeinsame Verbindungswerte von echtem Session-Sharing unterscheiden.
- [OPC-UA-Server als PDI-Gateway](opcua-server-gateway.md): Maschinendaten über PDI abrufen, normalisieren und als eigener, zunächst lesbarer OPC-UA-Server für ein übergeordnetes System veröffentlichen.
- [OPC-UA-Write-Step](../docs/adr/ADR-007-separater-opcua-write-step.md): implementierter Feature-Branch für explizit typisiertes OPC-UA-Schreiben; Sammel-Schreiben bleibt spätere Ausbaustufe.
