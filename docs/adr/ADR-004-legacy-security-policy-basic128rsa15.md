# ADR-004: Legacy-Support für Basic128Rsa15

- Status: Proposed
- Datum: 2026-12-01

## Kontext

Ein anzubindender OPC-UA-Server bietet `Basic128Rsa15` an. Die verwendete Eclipse-Milo-Version 0.6.16 kennt diese Security Policy, aber sie ist in der aktuellen Plugin-Auswahlliste nicht enthalten. Die OPC Foundation führt sie als veraltet.

## Entscheidung

Das Plugin nimmt `Basic128Rsa15` zur Kompatibilität in die Auswahl auf. Die UI zeigt bei der Auswahl eine Warnung und verlangt Bestätigung. Moderne Policies wie `Basic256Sha256` oder die verfügbaren AES-Policies sind zu bevorzugen. `Basic128Rsa15` wird nur genutzt, wenn der Server keine passendere Policy anbietet.

## Betrachtete Alternativen

- Den Server auf eine aktuelle Policy umstellen: bevorzugt, sofern der Betreiber dies unterstützt.
- `Basic128Rsa15` gar nicht unterstützen: sicherheitlich strikter, verhindert aber die Verbindung zu Legacy-Servern.

## Konsequenzen

- Legacy-Server können für kontrollierte Tests angebunden werden.
- Die Policy ist kryptografisch veraltet und sollte nicht die Standardkonfiguration werden.
- Ein verfügbarer sicherer Kanal authentisiert weiterhin den Server nur dann, wenn Zertifikatsprüfung aktiv bleibt. Eine aktivierte Trust-All-Option schwächt diese Identitätsprüfung zusätzlich.

## Verteidigung und Evidence

- Die Policy ist im Dialog sichtbar als Legacy-Wahl und löst vor der Aktivierung eine Warnung aus.
- Milo 0.6.16 enthält `SecurityPolicy.Basic128Rsa15`; Windows- und Linux-Builds bestanden am 2. Dezember 2026. Der Nutzer konnte `Basic128Rsa15` und `Sign` auswählen und Browse mit Zugangsdaten sowie Trust-All starten; die Verbindung scheiterte dennoch. Die Interoperabilität mit dem konkreten Zielserver ist daher nicht belegt.
- Security Policy und Message Security Mode müssen exakt zu einem vom Server angebotenen Endpoint passen. Der praktische Zielservertest bleibt offen.
