# Architekturentscheidungen (ADR)

ADRs halten langlebige technische Entscheidungen mit Kontext, Alternativen und Konsequenzen fest. Sie ersetzen weder Implementierung noch Benutzer- und Betriebsdokumentation.

Ein ADR ist sinnvoll, wenn eine Entscheidung Plattformkompatibilität, öffentliche/plugin-interne Verträge, Security, Laufzeitverhalten, Paketierung oder eine spätere Migration wesentlich beeinflusst. Routineimplementierungen und rein lokale reversible Details brauchen kein ADR.

## Status

| Status | Bedeutung |
|---|---|
| Proposed | Empfehlung oder Entwurf; noch nicht als verbindliche Projektentscheidung übernommen. |
| Accepted | Bewusst übernommen und für den aktuellen Stand führend. |
| Rejected | Geprüft und verworfen; Begründung bleibt erhalten. |
| Superseded | Durch ein späteres ADR ersetzt. |
| To-Do | ADR-würdiges Thema, dessen Entscheidung noch offen ist. |

Nur der Nutzer kann eine Proposed-Entscheidung als Accepted bestätigen. Eine erfolgreiche lokale Umsetzung allein macht sie nicht Accepted.

## Pflege

- Dateinamen: `ADR-NNN-kurzer-titel.md`; Nummern fortlaufend und einmalig vergeben.
- Vor dem Anlegen die Liste und verwandte ADRs prüfen, um Duplikate zu vermeiden.
- Kurz halten: Kontext, Entscheidung, Alternativen, Folgen, Verteidigung/Nachweis und offene Punkte.
- Bei Status-, Titel-, Scope- oder Inhaltsänderung Register und Verteidigungsregister gegenprüfen.
- Eine ersetzte Entscheidung markieren, nicht löschen. Historische Nachweise nicht nachträglich umschreiben.

## Vorlage

```markdown
# ADR-NNN: Titel

- Status: Proposed
- Datum: YYYY-MM-DD

## Kontext
Welches Problem oder welche Rahmenbedingung verlangt eine Entscheidung?

## Entscheidung
Was wird entschieden und welche Grenzen gelten?

## Betrachtete Alternativen
- Alternative und Grund für Annahme oder Ablehnung.

## Konsequenzen
Nutzen, Kosten, Risiken und bewusst offene Fragen.

## Verteidigung und Evidence
Welche Prüfung, Laufzeitregel oder Reviewregel kann einen Verstoß sichtbar machen?
Welche konkreten Nachweise gibt es und was beweisen sie nicht?
```

## Register

| ADR | Titel | Status | Kurzinhalt |
|---|---|---|---|
| [ADR-001](ADR-001-gemeinsames-plugin-fuer-windows-und-linux.md) | Gemeinsames Plugin mit OS-spezifischen Build-Skripten | Accepted | Eine Java-Codebasis und ein gemeinsames Plugin-ZIP; Windows und Linux bekommen eigene Build-/Installationsskripte. Laufzeitunterstützung wird pro Plattform unabhängig validiert. |
| [ADR-002](ADR-002-podman-simulator-unter-wsl.md) | Podman-Simulator unter WSL mit anonymem Lesezugriff | Proposed | Lokaler OPC-UA-Simulator als Container; Zugriff aus Windows über die aktuelle WSL-IP. Anonyme Sessions dürfen browsen und lesen, aber nicht schreiben oder Methoden aufrufen. |
| [ADR-003](ADR-003-temporaere-zertifikatspruefung-fuer-tests.md) | Explizite Trust-All-Option für kontrollierte OPC-UA-Tests | Accepted | Trust-All ist standardmäßig aus, wird bestätigt und in der Transformation gespeichert; es wirkt bei sicherer Policy in Browse, Preview und Step-Lauf. |
| [ADR-004](ADR-004-legacy-security-policy-basic128rsa15.md) | Legacy-Support für Basic128Rsa15 | Proposed | Policy ist für Serverkompatibilität auswählbar, wird als veraltet markiert und nur nach ausdrücklicher Warnungsbestätigung genutzt. |
| [ADR-005](ADR-005-dynamische-nodeids-aus-pdi-zeilen.md) | Dynamische NodeIds aus PDI-Zeilen | Proposed | NodeId und Namespace-URI kommen pro endlicher Eingangszeile; Zeilen werden gepuffert, Kontext wird durchgereicht und OPC-UA-Felder erhalten ein Präfix. |
| [ADR-006](ADR-006-sammel-lesen.md) | Optionales Sammel-Lesen | Accepted | Eine Checkbox liest alle ausgewählten NodeIds pro normalem Lese-/Polling-Durchlauf mit einem OPC-UA-Read-Serviceaufruf; die Ausgabe bleibt je NodeId eine PDI-Zeile. |
| [ADR-007](ADR-007-separater-opcua-write-step.md) | OPC-UA-Schreiben als eigener PDI-Step | Accepted | Der Write-Step konvertiert Werte mit explizitem OPC-UA-Datentyp und liefert Schreibstatus pro Eingangszeile; Sammel-Schreiben bleibt später. |
| [ADR-008](ADR-008-opcua-server-step.md) | OPC-UA-Server-Step für PDI | Proposed | Eigenständiger Server-Plugin-Bereich; explizit deklarierte, lesbare Variablen werden konfiguriert und optional aus PDI-Eingangszeilen aktualisiert. Laufzeit-, Sicherheits- und Paketierungsdetails sind noch zu bestätigen. |
| [ADR-009](ADR-009-opcua-read-quality-and-gap-routing.md) | OPC-UA-Read-Qualität und Aufnahmelücken über den Fehlerpfad | Proposed | Schlechte Statuswerte optional auf den PDI-Fehlerpfad leiten und beobachtete Verbindungsunterbrechungen sowie gezählte Trigger-Queue-Verluste als Diagnoseereignisse ausgeben. |
| [ADR-010](ADR-010-opcua-model-server-v1.md) | OPC UA Model Server V1 mit lokalem NodeSet2 | Proposed | NodeSet2-Modell lokal und ohne Netzwerk-Nachladen laden; eine explizite, quellbezogene Bindung aktualisiert nur typisierte Zielvariablen. Der V1-Importer unterstützt einen begrenzten Modellumfang und muss andere Konstrukte fail-fast ablehnen. |
