# ADR-007: OPC-UA-Schreiben als eigener PDI-Step

- Status: Accepted
- Datum: 2026-12-03

## Kontext

OPC-UA-Schreiben hat Seiteneffekte und andere Fehlerfolgen als Lesen. Es benötigt explizite Datentyp-Konvertierung, Schreibstatus je Node und eine bewusste Stop-/Fortsetzen-Strategie. Das Einmischen dieser Semantik in den Read-Step würde dessen bestehendes Verhalten und Ausgabe unnötig verkomplizieren.

## Entscheidung

Schreiben wird als separater `OPC UA Write`-Step implementiert. Jede Eingangszeile beschreibt genau eine NodeId, einen Wert und einen Datentyp. NodeId, Namespace (optional), Wert und Datentyp werden aus getrennt konfigurierten PDI-Eingabefeldern gelesen. Der Datentyp muss einer der explizit unterstützten Werte sein und wird ohne Beachtung der Groß-/Kleinschreibung streng konvertiert. Dadurch kann eine einzige vorgelagerte Grid-/CSV-Quelle verschiedene NodeIds mit verschiedenen Typen an denselben Writer liefern. Der Step hängt NodeId, kanonischen Datentyp, OPC-UA-Status und Good/Bad-Kennzeichen an die durchgereichte Eingangszeile an. Bei schlechtem Serverstatus stoppt der Step standardmäßig nach Ausgabe der Statuszeile; optional kann er mit der nächsten Zeile fortfahren. Konvertierungs-, Protokoll- und Transportfehler stoppen immer. Mehrere Werte pro Write-Aufruf bleiben eine spätere Erweiterung.

## Betrachtete Alternativen

- Schreibfunktion in `OPC UA Read` ergänzen: verworfen, da Seiteneffekte und Fehlersemantik getrennte Benutzerführung benötigen.
- Einen festen Datentyp im Step-Dialog für alle Zeilen wählen: verworfen, weil dadurch pro Step/Typ ein eigener Input-/Write-Zweig nötig würde.
- Datentyp aus dem Java-Wert ableiten: verworfen, weil die Laufzeitdarstellung in CSV/Grid/PDI nicht eindeutig den gewünschten OPC-UA-Typ festlegt.
- Alle Schreibvorgänge stets fortsetzen: verworfen, da der Aufrufer einen fehlgeschlagenen Schreibstatus standardmäßig sofort bemerken muss.

## Konsequenzen

- Bestehende Read-Transformationen behalten ihre Semantik.
- Der Step führt zunächst einen OPC-UA-Write-Serviceaufruf je Eingangszeile aus; das ist einfach zuzuordnen, aber bei großen Datenmengen weniger effizient.
- Der Quell-Step muss einen unterstützten OPC-UA-Typ als Textwert liefern. Der Dialog listet die erlaubten Namen und die Laufzeit validiert jede Zeile, bevor ein OPC-UA-Schreibaufruf erfolgt.
- Serverberechtigungen und Serverstatus bleiben maßgeblich; ein erfolgreicher Clientaufruf garantiert keine anwendungsseitige Prozesswirkung.
- Das gemeinsame Plugin-ZIP und die bestehende Milo-Clientverbindung werden wiederverwendet.

## Verteidigung und Evidence

- Konverter-Unit-Tests prüfen unterstützte Typen, Wertebereiche, ungültige Konvertierungen und null Werte; Metadaten-/Pan-Fixtures prüfen feldweise Typzuordnung.
- PDI-Metadaten- und Runner-Regressionen prüfen Step-Registrierung, XML-Konfiguration und Ergebnisfelder. Live-Schreiben ist gegen einen explizit beschreibbaren Simulator-Knoten zu prüfen, sobald dafür eine sichere Testkonfiguration vorhanden ist.
- Build und headless Tests belegen keine Interoperabilität mit allen OPC-UA-Servern und keine manuelle Spoon-Dialogprüfung.
