# ADR-003: Explizite Trust-All-Option für kontrollierte OPC-UA-Tests

- Status: Accepted
- Datum: 2026-12-01

## Kontext

Bei der Entwicklung und Erstverbindung zu einem OPC-UA-Server kann dessen Zertifikat noch nicht lokal vorliegen. Eine Testverbindung scheitert dann an der Vertrauensprüfung, obwohl Endpoint und Security Policy ansonsten korrekt konfiguriert sein können. Für einen Ende-zu-Ende-Test muss diese Einstellung auch beim Transformationslauf wirken können.

## Entscheidung

Die Step-Konfiguration darf optional jedes Serverzertifikat akzeptieren. Die Option ist standardmäßig aus, wird beim Einschalten ausdrücklich bestätigt und in der Transformation gespeichert. Sie gilt für Browse, Preview und den Laufzeit-Step, wenn eine sichere Security Policy ausgewählt ist. Bei `None` wird die Einstellung ignoriert, da dort keine Serverzertifikatsprüfung stattfindet. Ohne Trust-All verlangt der Client weiterhin ein explizit ausgewähltes und vertrautes Serverzertifikat. Trust-All überspringt nur die lokale Prüfung der Serveridentität; bei `Sign` und `SignAndEncrypt` bleiben Zertifikatsaustausch und Message Security aktiv.

Die Option hebt weder die Client-Regel auf, dass Read/Write bei einem `None`-Security-Endpoint keine Username-/Passwort-Anmeldung verwenden, noch aktiviert sie anonyme Anmeldung. Sie ist ausschließlich für kontrollierte Testumgebungen vorgesehen. Der Server-Step hat eine getrennte, ausdrücklich unsichere Username-Option für lokale `None`-Endpoints; deren Klartextübertragung ist in [ADR-008](ADR-008-opcua-server-step.md) dokumentiert.

## Betrachtete Alternativen

- Serverzertifikat immer explizit auswählen: sicherer Standard, aber vor dem ersten Browse/Preview oft noch nicht verfügbar.
- Trust-All standardmäßig einschalten: verworfen, weil die Serveridentität und damit potenziell Zugangsdaten nicht authentisiert würden.
- Vom Server exportiertes Zertifikat verwenden: bevorzugt für reguläre Verbindungen und Step-Läufe; bleibt unverändert verfügbar.

## Konsequenzen

- Entwickler können Browse, Preview und eine Testtransformation mit einem selbstsignierten oder lokal noch nicht vertrauten Zertifikat testen.
- Eine aktive Netzwerk-Manipulation kann einen fremden Server als Ziel ausgeben. Die Option darf daher nicht in untrusted Netzwerken genutzt werden.
- Die Bestätigung und der Warnhinweis müssen sichtbar bleiben; der Laufzeit-Step muss die aktive Einstellung in sein Log schreiben.
- Eine erfolgreiche Testtransformation mit dieser Option belegt nicht, dass die Serveridentität authentisiert oder ein produktionssicherer Verbindungspfad eingerichtet ist.

## Verteidigung und Evidence

- Im Step-Dialog ist das Kästchen standardmäßig aus; Aktivierung zeigt eine Bestätigungswarnung.
- Die Auswahl wird im KTR-XML serialisiert. Der Laufzeit-Step protokolliert bei aktiver Option eine Sicherheitswarnung.
- Windows- und Linux-Builds mit Java 11 sowie die jeweiligen Unit-, Live-Integration- und Pan-Suiten bestanden am 2. Dezember 2026. Diese Prüfungen belegen nicht gezielt den Trust-All-Pfad. Ein manueller Spoon-Test mit sicherem OPC-UA-Endpoint und bestätigtem Zertifikatsbypass bleibt offen.
- Follow-up am 2. Dezember: Checkbox zur besseren Sichtbarkeit direkt unter Policy/Mode verschoben und mit `Trust All` bezeichnet. Windows-Build sowie 7 Unit-/Regressionstests bestanden; der JUnit-Test prüft `Y`/`N`-Dekodierung. Sichtbarkeit und KTR-Wiederöffnung im Spoon-Dialog bleiben manuell zu bestätigen.
