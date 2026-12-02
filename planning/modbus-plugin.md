# Plan: Modbus-Input für PDI

**Status:** Idee / Erkundung – Gerät und Schnittstellenprofil noch nicht bekannt
**Stand:** 2. Dezember 2026

## Ziel

Prüfen, wie PDI Messwerte einer Anlage über deren Modbus-Schnittstelle zuverlässig und zunächst ausschließlich lesend einlesen kann. Ein eigener PDI-Input-Step wäre eine Option, falls er wiederverwendbar ist und die Inbetriebnahme mit Register- und Datentypzuordnung vereinfacht.

## Ausgangslage

Der Nutzer möchte auf eine Anlage mit Modbus-Schnittstelle zugreifen und hat mit Modbus noch wenig Erfahrung. Zu Gerät, Kommunikationsweg und Registerbelegung liegen noch keine Angaben vor.

Modbus unterscheidet mehrere Datenbereiche: Discrete Inputs und Coils für einzelne Bits sowie Input Registers und Holding Registers für 16-Bit-Wörter. Das Protokoll beschreibt außerdem Funktionen zum Lesen und Schreiben. Die vom Gerätehersteller angegebene Registertabelle ist deshalb nötig, um Adressen, Zugriff und Interpretation der Rohdaten richtig zuzuordnen. Eine herstellerspezifische Tabelle kann Adressen anders notieren als die Protokolladresse.

Modbus ist keine REST-Schnittstelle. Wenn das Gerät Modbus TCP oder Modbus RTU anbietet, kann der allgemeine PDI REST Client diese Protokolle nicht direkt ansprechen. Falls die Anlage zusätzlich ein Gateway mit REST, OPC UA oder MQTT bereitstellt, sollte diese Integrationsmöglichkeit mitgeprüft werden.

## Inspiration: Modbus-Clients als Referenz

Der Nutzer hat zwei Modbus-Clients als mögliche Inspiration genannt:

- [QModbusExplorer](https://github.com/ExplorerOL/qModbusExplorer) beschreibt Bedienung für Modbus RTU und TCP sowie einen Bus-Monitor. Das kann Anregungen für Verbindungseinrichtung und Diagnose liefern. Das Repository führt **GPL-3.0-or-later** als Lizenz.
- [OpenModScan](https://github.com/sanny32/OpenModScan) beschreibt Unterstützung für Modbus TCP und RTU, Register-/Coil-Operationen, Address Scan, Scanner, Message Parser und Logging. Es ist unter **MIT** lizenziert.

Beide Projekte dienen zunächst als Funktions- und UX-Referenz, nicht als Kopierquelle. Vor konkreter Codeübernahme oder Library-Nutzung wären zusätzlich Quellpfade, Copyright-Hinweise und Lizenzbedingungen der einzelnen Abhängigkeiten zu prüfen. Der Status als MIT-lizenziert bei OpenModScan beseitigt diese Prüfung der mitgelieferten Komponenten nicht.

Für unser PDI-Vorhaben können Bedienkonzepte wie Verbindungsprofil, Auswahl des Datenbereichs, Startadresse und Anzahl, Polling, sichtbare Roh-/Dekodierwerte sowie verständliche Diagnose als Anregung dienen. Der Prototyp an der Anlage bleibt zunächst auf dokumentierte Leseoperationen beschränkt.

## Erkundungsfragen

1. Welche Anlage, Steuerung oder welches Modbus-Gateway ist das Ziel? Gibt es ein Handbuch und eine Register-/Variablentabelle?
2. Ist die Schnittstelle **Modbus TCP** über Ethernet oder **Modbus RTU** über serielle Leitung/RS-485? Gibt es einen Gateway-Server?
3. Für TCP: welche erreichbare Adresse und welcher Port, und verlangt das Gerät eine Unit-ID? Für RTU: welcher serielle Adapter, Port, Baudrate, Parität, Datenbits, Stopbits und Slave-ID?
4. Welche konkreten Punkte sollen eingelesen werden? Für jeden Punkt: Datenbereich, Herstelleradresse, Anzahl Register/Bits, Lesen oder Schreiben, erwarteter Datentyp, Skalierung/Einheit und gewünschte Aktualisierungsrate.
5. Bei Werten über ein 16-Bit-Register: Wie sind Byte- und Wortreihenfolge, Vorzeichen und Skalierung laut Hersteller definiert?
6. Existiert bereits ein zugelassener Client (zum Beispiel QModbusExplorer), mit dem wir zuerst nur lesend die Verbindung und ein bekanntes Register prüfen können?
7. Gibt es zusätzlich einen freigegebenen REST-, OPC-UA- oder MQTT-Gateway-Endpunkt, der die Register bereits in semantische Variablen umsetzt?

## Empfehlung für das Vorgehen

- Mit QModbusExplorer oder einem anderen zugelassenen Client zunächst eine einzelne, dokumentierte Messgröße **nur lesend** prüfen. Keine Schreibfunktion an der Anlage ausprobieren.
- Gerätekonfiguration und Registermap beschaffen und mit einer konkreten Zielvariable durchgehen, bevor wir Protokoll, Bibliothek oder Plugin-Grenzen festlegen.
- Falls ein Gateway den Anlagenwert bereits als OPC UA oder REST bereitstellt, prüfen, ob eines der vorhandenen PDI-Integrationsmuster ausreicht.
- Wenn direkter Modbus-Zugriff nötig ist und mehrere Register als typisierte PDI-Zeilen eingelesen werden sollen, einen eigenen, vom OPC-UA-Plugin getrennten Modbus-Input-Step erwägen. Für einen ersten Prototyp zunächst das bestätigte Transportprofil wählen (wahrscheinlich TCP oder RTU; noch nicht entschieden) und den Umfang lesend halten.

## Möglicher MVP-Umfang

Erst nach Erkundung festlegen. Mögliche Bausteine:

- Verbindung mit dem bestätigten Modbus-Profil und einstellbaren Timeouts;
- lesendes Erfassen der benötigten Bits oder 16-Bit-Registerbereiche;
- konfigurierbare Geräte-/Unit-ID, Startadresse und Menge;
- explizite Datentyp-, Vorzeichen-, Skalierungs- und Byte-/Wortreihenfolge-Zuordnung gemäß Registermap;
- Ausgabe von Rohwert und dekodiertem Wert mit Status und Zeitstempel;
- Polling mit klarer Rate, Abbruch und aussagekräftigem Fehlerlog;
- Tests mit einem lokalen synthetischen Modbus-Server und denselben PDI-/Pan-Teststrategien unter Windows und Linux.

Schreibende Modbus-Funktionen, Auto-Discovery, Bus-Monitoring und eine vollständige Registermap-GUI gehören nicht automatisch zum ersten MVP. Schreibzugriff wird nur dann geplant, wenn ein konkreter, autorisierter Anwendungsfall besteht und ein sicherer Testaufbau verfügbar ist.

## Referenzen

- [QModbusExplorer auf GitHub](https://github.com/ExplorerOL/qModbusExplorer) – vom Nutzer genannte Funktions-/UX-Inspiration; laut Repository GPL-3.0-or-later.
- [OpenModScan auf GitHub](https://github.com/sanny32/OpenModScan) – vom Nutzer genannte Funktions-/UX-Inspiration; laut Repository MIT-lizenziert, mit eigenem Modul- und Abhängigkeitsbestand.
- [Modbus Organization: Spezifikationen und Implementierungsleitfäden](https://www.modbus.org/modbus-specifications)
- [Modbus Application Protocol Specification V1.1b3](https://www.modbus.org/docs/Modbus_Application_Protocol_V1_1b3.pdf)
- [Modbus Organization: Einführung und Datenmodell](https://www.modbus.org/introduction-to-modbus)
