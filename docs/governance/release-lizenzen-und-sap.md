# Release-Lizenzen und SAP-Plugin

**Stand: 2. Dezember 2026**

Diese Notiz hält unsere derzeitige Lizenz- und Release-Einordnung fest. Sie ersetzt keine rechtliche Prüfung der konkreten Verteilung. Vor einem öffentlichen Release sind die tatsächlich enthaltenen Dateien und ihre jeweils geltenden Lizenzbedingungen maßgeblich.

## Lizenz des eigenen Repositories

Das Sammelrepository ist mit der MIT-Lizenz versehen. Sie gilt für die eigenen Projektbestandteile, soweit in einer Datei oder einem Unterverzeichnis keine abweichende Lizenz genannt ist. Ein öffentliches GitHub-Repository ist damit grundsätzlich vereinbar: Der Quellcode wird öffentlich bereitgestellt und darf unter den MIT-Bedingungen verwendet und weitergegeben werden.

Die MIT-Lizenz macht Drittanbieter-Bibliotheken nicht zu MIT-Code. Bestandteile unter Apache-2.0, EPL-2.0, LGPL oder einer anderen Lizenz behalten ihre jeweilige Lizenz. Sie können neben eigenem MIT-Code verwendet oder ausgeliefert werden, wenn die Bedingungen für genau diese Bestandteile eingehalten und ihre Herkunft und Lizenz klar dokumentiert werden. Lizenztexte und vorhandene Attributionshinweise müssen beim Weitergeben erhalten bleiben.

## Was vor einem Plugin-Release zu prüfen ist

Für unser Veröffentlichungsziel ist die gebaute Plugin-ZIP besonders wichtig: `opc-ua-plugin/src/assembly/plugin.xml` packt die Runtime-Abhängigkeiten in das ZIP-Verzeichnis `lib/`. Deshalb muss die Release-Prüfung die tatsächlich aufgelösten und gebündelten Abhängigkeiten einschließlich ihrer transitiven Runtime-Abhängigkeiten erfassen; ein Blick nur auf die direkten Einträge in der `pom.xml` reicht nicht.

Vor dem nächsten Release sind mindestens folgende Schritte verpflichtend:

1. Das Release-ZIP bauen und den Inhalt kontrollieren.
2. Die tatsächlich enthaltenen JARs mit dem Maven-Runtime-Abhängigkeitsbaum abgleichen.
3. Für jede mitgelieferte Komponente Version, Lizenz, Herkunft und nötige Hinweise ermitteln.
4. `THIRD-PARTY-NOTICES` mit den nötigen Lizenztexten und vorhandenen `NOTICE`-Angaben erstellen und in das ZIP aufnehmen.
5. Prüfen, dass README/Release-Beschreibung die Projektlizenz nicht fälschlich auf Drittanbieter-Komponenten ausdehnt.
6. Das fertige ZIP und den Nachweis der Lizenzprüfung zusammen mit der Release-Version dokumentieren.

Eine SBOM (zum Beispiel SPDX oder CycloneDX) kann diese Liste maschinenlesbar ergänzen. Sie ersetzt die nötigen Lizenztexte und Attributionen im Paket nicht.

### Bekannte Bestandteile

- Das Plugin hängt direkt von `org.eclipse.milo:sdk-client:0.6.16` ab. Eclipse Milo steht unter EPL-2.0. Das Plugin-ZIP enthält diese Bibliothek sowie weitere Runtime-Abhängigkeiten; die vollständige Paketliste ist beim nächsten Release neu aus dem konkreten Build zu ermitteln.
- Der OPC-UA-Simulator unter `opc-ua-server/` hängt unter anderem von `asyncua` ab, das LGPL-3.0 oder später verwendet. Diese Simulator-Abhängigkeit gehört nicht automatisch in das Plugin-ZIP. Falls künftig ein Simulator-Container oder gebündelte Simulator-Abhängigkeiten veröffentlicht werden, muss die Lizenzprüfung dieses Artefakt separat einschließen.
- Für transitive Java- und Python-Abhängigkeiten ist in diesem Dokument noch keine vollständige Lizenzinventur festgeschrieben. Eine solche Inventur ist Teil der Release-Prüfung und darf nicht aus einer früheren Paketversion übernommen werden.

## SAP Input in PDI 9.4 und ein mögliches eigenes Plugin

Der SAP Input Step ist in der betrachteten PDI-9.4-Installation vorhanden, wird in der Oberfläche aber als **Deprecated** kategorisiert. Das bedeutet nach unserer bisherigen Prüfung nicht, dass er zwangsläufig entfernt ist: Man kann zunächst den vorhandenen Step mit einer passenden lokalen SAP-Installation testen. Die konkrete Nutzbarkeit hängt unter anderem von PDI-Version, SAP-JCo-/IDoc-Library-Version, Konfiguration und erreichbarem SAP-System ab. Die Kennzeichnung als Deprecated sollte bei einer längerfristigen Lösung als Wartungs- und Kompatibilitätsrisiko betrachtet werden.

Der Nutzer hat SAP Java Connector (JCo) und SAP Java IDoc Library SDKs lokal unter `Downloads/ERP/idoc-lab/` abgelegt. Diese SDKs und ihre Binärdateien sind nicht Bestandteil dieses öffentlichen Repositories. Sie dürfen nicht in Git, Plugin-ZIPs, Test-Fixtures oder Releases kopiert werden, solange eine dafür geltende SAP-Lizenz beziehungsweise ausdrückliche Weitergabeberechtigung das nicht erlaubt. Die MIT-Lizenz dieses Repositories erteilt keine Rechte an SAP-Komponenten.

Für die weitere Richtung gilt folgende Arbeitsentscheidung:

- Zuerst den mit PDI 9.4 gelieferten SAP Input Step und die lokale SAP-Installation praktisch evaluieren, sofern das Ziel nur ist, bestehende IDoc-Daten einzulesen.
- Wenn ein eigener, wartbarer Step nötig wird, den vorhandenen Step als fachliche und UX-Referenz untersuchen. Nicht dessen Quellcode, Klassen, Ressourcen oder proprietäre SAP-Bibliotheken übernehmen, bevor deren Lizenz und eine zulässige Wiederverwendung geklärt sind.
- Ein eigenes SAP-Plugin sollte gegen die offiziell für diesen Zweck freigegebenen SAP-Schnittstellen und SDKs entwickelt werden. SAP-JCo-/IDoc-Bibliotheken bleiben dabei lokal beziehungsweise werden von Anwendern entsprechend den SAP-Bedingungen bereitgestellt; sie werden nicht automatisch mit dem öffentlichen Plugin gebündelt.
- OPC-UA-Plugin und ein etwaiges SAP-Plugin bleiben konzeptionell getrennte Integrationen. Die vorhandene MIT-Lizenz des OPC-UA-Repositories ist keine Freigabe zur Weitergabe von SAP-Software.

Diese Punkte halten die bisherige technische Einschätzung fest. Vor einer tatsächlichen SAP-Veröffentlichung müssen die aktuellen SAP-Nutzungs- und Weitergabebedingungen für die konkret verwendeten SDKs geprüft werden.

## Referenzen

- Repository-Lizenz: [`LICENSE`](../../LICENSE)
- Plugin-Abhängigkeiten: [`opc-ua-plugin/pom.xml`](../../opc-ua-plugin/pom.xml)
- Plugin-Paketierung: [`opc-ua-plugin/src/assembly/plugin.xml`](../../opc-ua-plugin/src/assembly/plugin.xml)
- [MIT License](https://opensource.org/license/mit)
- [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0.html)
- [Eclipse Milo License, EPL-2.0](https://github.com/eclipse-milo/milo/blob/main/LICENSE.md)
- [asyncua-Projekt und Lizenzangabe](https://github.com/FreeOpcUa/opcua-asyncio)
- [SAP Connector Informationen](https://support.sap.com/en/product/connectors.html)
