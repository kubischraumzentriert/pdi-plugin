# OPC-UA-Server als PDI-Gateway

**Stand:** 3. Dezember 2026

**Status:** bestätigter Anwendungsfall; Architektur und Implementierung noch zu untersuchen

## Zielbild

PDI läuft auf einem IPC und verbindet einen OPC-UA-Server der Maschine mit einem übergeordneten OPC-UA-Client:

```text
Maschinen-OPC-UA-Server → OPC UA Read → PDI-Transformation/Normalisierung
                         → OPC-UA-Server in PDI → übergeordnetes System
```

Die Transformation kann Namen und Einheiten vereinheitlichen, Werte skalieren und ausgewählte Maschinendaten unter stabilen NodeIds neu veröffentlichen. Die bestehende Read-/Write-Clientfunktion bleibt ein eigener Plugin-Bereich; der OPC-UA-Server erhält ein separates PDI-Plugin beziehungsweise Maven-Modul.

## Vorgeschlagene Laufzeit

- Ein Server-Step konsumiert Zeilen aus vorgelagerten PDI-Steps und aktualisiert die ihm zugeordneten OPC-UA-Variablen.
- Die Namespace- und NodeId-Zuordnung wird explizit konfiguriert. Eingangszeilen dürfen nicht unkontrolliert neue Serverknoten anlegen.
- Der Step startet den Server während der Transformation und stoppt ihn beim Stoppen beziehungsweise Beenden der Transformation.
- Die Transformation muss während der Bereitstellung aktiv bleiben. Zu prüfen ist ein klarer Wartezustand, auch wenn ein vorgelagerter Datenstrom vorübergehend keine Zeilen liefert oder endet.
- Veröffentlichte Variablen sollen Wert, Quellzeit und OPC-UA-Status/Qualität tragen. Bei Verbindungsausfall darf ein letzter Wert nicht stillschweigend wie ein aktueller Wert erscheinen.

## Sicherheitsgrenzen

Der IPC hat zwei getrennte OPC-UA-Verbindungen:

1. **IPC als Client zur Maschine:** Endpoint, Serverzertifikat, Security Policy/Mode und Anmeldung für den Maschinenserver.
2. **IPC als Server für das übergeordnete System:** eigene Serveridentität und Zertifikate, sichere Endpoints, Benutzer-/Rollenzuordnung und lesender Zugriff auf die freigegebenen Knoten.

Stärkere Sicherheit auf der Verbindung zum übergeordneten System schützt diese Verbindung. Sie ändert nicht automatisch die Sicherheit der Verbindung zur Maschine. Der Server soll zunächst nur ausgewählte Variablen lesbar anbieten; Schreibzugriff, Methoden und weitere Serverfunktionen sind getrennt zu begründen. Endpoint-Bindung und Firewallregeln müssen den IPC auf das vorgesehene Netz beschränken.

Eclipse Milo stellt Client- und Server-SDKs bereit. Das aktuelle Plugin nutzt Milo `0.6.16` und Java 11; vor der Modulwahl ist die Server-SDK-Kompatibilität mit diesem Ziel erneut zu bauen und zu prüfen. Die aktuelle Milo-Hauptlinie verlangt Java 17+, daher ist sie nicht ohne Änderung des PDI-/Java-Ziels austauschbar.

## Umsetzungsschritte

1. Knotenmodell, Mapping aus PDI-Zeilen, Datentypen, Qualität/Zeitstempel und Server-Lebenszyklus festlegen.
2. Separates PDI-Server-Plugin mit sicherem Endpoint und zunächst nur lesbaren Knoten entwerfen.
3. Gegen einen lokalen OPC-UA-Client prüfen: Browse, Read, Aktualisierung, Stale-/Bad-Status, Stop/Neustart und Zugriffsbeschränkung.
4. Plattformbuilds und Transformationstest auf Windows und Linux ergänzen. Keine produktiven Maschinenwerte oder Zertifikate als Testdaten einchecken.

## Referenzen

- [Eclipse Milo Server Guide](https://github.com/eclipse-milo/milo/wiki/Server)
- [Milo Server Access Control](https://github.com/eclipse-milo/milo/wiki/Server-Access-Control)
- [OPC UA Security Model](https://reference.opcfoundation.org/specs/OPC-10000-2/4)
