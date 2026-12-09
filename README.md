# Pentaho Data Integration Plugins

- [OPC UA Plugin](opc-ua-plugin/README.md): Eclipse Milo client step for PDI.
- [OPC UA Server-Step](opc-ua-plugin/docs/opcua-server-step.md): Server-Sicht und aktueller Entwicklungsumfang.
- [OPC UA Model Server V1](opc-ua-plugin/docs/model-server-v1.md): NodeSet2-Modell, synthetische Vertragszuordnung und Pan-Beispiel.
- [OPC UA Test Server](opc-ua-server/README.md): local Python simulator and security setup.
- [HTTP / REST Client Beispiel](http-pdi-example/README.md): synthetischer PPORDERHEAD-Abruf mit PDI REST Client und JSON Input.

## Entwicklung und Entscheidungen

- [AGENTS.md](AGENTS.md) ist der automatische Einstieg für Codex und andere Coding-Agents.
- [Entwicklungs- und PR-Ablauf](docs/development/WORKFLOW.md) beschreibt Branches, Pull Requests und Prüfnachweise.
- [ADRs](docs/adr/README.md) halten dauerhafte technische Entscheidungen fest.
- Das [Verteidigungsregister](docs/governance/Architekturentscheidungen_Verteidigungsregister.md) verbindet wichtige Entscheidungen mit ihrer Prüfung und dem vorhandenen Nachweis.
- [Release-Lizenzen und SAP-Plugin](docs/governance/release-lizenzen-und-sap.md) dokumentiert Drittanbieter-Lizenzen, die Release-Prüfung und unsere SAP-Einschätzung.
- [Planung und Ideen](planning/README.md) sammelt mögliche Erweiterungen und deren Erkundungsstand.

Das Plugin wird auf Windows und Linux aus derselben Java-Codebasis gebaut. Betriebssystemspezifische Skripte erzeugen dasselbe Plugin-ZIP und installieren es in `PDI_HOME/plugins/pdi-opcua-plugin`. Das ZIP-Paketformat ist entschieden; der tatsächliche Supportstatus der Laufzeit steht im [Statusanker](opc-ua-plugin/statusanker.md).
