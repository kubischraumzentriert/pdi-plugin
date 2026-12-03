# ADR-007: OPC-UA-Schreiben als eigener PDI-Step

- Status: Accepted
- Datum: 2026-12-03

## Kontext

OPC-UA-Schreiben hat Seiteneffekte und andere Fehlerfolgen als Lesen. Es benötigt explizite Datentyp-Konvertierung, Schreibstatus je Node und eine bewusste Stop-/Fortsetzen-Strategie. Der Zielknoten muss für einen einzelnen manuellen Write leicht auffindbar sein. Einmischen dieser Semantik in den Read-Step würde dessen bestehendes Verhalten und Ausgabe unnötig verkomplizieren.

## Entscheidung

Schreiben bleibt ein separater `OPC UA Write`-Step und unterstützt zwei Modi. Im Einzelknotenmodus wird eine Variable per Browse ausgewählt (genau eine NodeId mit Namespace-URI), Wert und expliziter Datentyp werden im Dialog eingetragen; der Step führt einen Write pro Transformationslauf aus und gibt den Schreibstatus aus. Dieser Modus benötigt keinen Vorgänger-Step. Im Eingangszeilenmodus beschreibt jede Eingangszeile genau eine NodeId, einen optionalen Namespace, einen Wert und einen Datentyp. Der Datentyp wird streng konvertiert; eine vorgelagerte Grid-/CSV-Quelle kann unterschiedliche Nodes und Typen liefern. Die vier Ergebnisfelder werden an die Eingangszeile angehängt. Bei schlechtem Serverstatus stoppt der Eingangszeilenmodus standardmäßig nach Ausgabe der Statuszeile; optional kann er mit der nächsten Zeile fortfahren. Konvertierungs-, Protokoll- und Transportfehler stoppen immer. KTRs ohne `writeMode` behalten den bisherigen Eingangszeilenmodus. Mehrere Werte pro Write-Aufruf bleiben eine spätere Erweiterung.

## Betrachtete Alternativen

- Schreibfunktion in `OPC UA Read` ergänzen: verworfen, da Seiteneffekte und Fehlersemantik getrennte Benutzerführung benötigen.
- Einen festen Datentyp im Eingangszeilenmodus wählen: verworfen, weil dadurch pro Step/Typ ein eigener Input-/Write-Zweig nötig würde. Im Einzelknotenmodus ist ein manueller Typ dagegen Teil der Bedienung für genau einen Write.
- Datentyp aus dem Java-Wert ableiten: verworfen, weil die Laufzeitdarstellung in CSV/Grid/PDI nicht eindeutig den gewünschten OPC-UA-Typ festlegt.
- Alle Schreibvorgänge stets fortsetzen: verworfen, da der Aufrufer einen fehlgeschlagenen Schreibstatus standardmäßig sofort bemerken muss.

## Konsequenzen

- Bestehende Read-Transformationen behalten ihre Semantik.
- Im Einzelknotenmodus führt der Step einen OPC-UA-Write-Serviceaufruf pro Lauf aus. Der Eingangszeilenmodus führt einen Aufruf pro Zeile aus; das ist einfach zuzuordnen, aber bei großen Datenmengen weniger effizient.
- Im Eingangszeilenmodus muss der Quell-Step einen unterstützten OPC-UA-Typ als Textwert liefern. Im Einzelknotenmodus prüft der Dialog den manuellen Wert gegen den ausgewählten Typ; der Laufzeitpfad validiert ihn erneut.
- Serverberechtigungen und Serverstatus bleiben maßgeblich; ein erfolgreicher Clientaufruf garantiert keine anwendungsseitige Prozesswirkung.
- Das gemeinsame Plugin-ZIP und die bestehende Milo-Clientverbindung werden wiederverwendet.

## Verteidigung und Evidence

- Konverter-Unit-Tests prüfen unterstützte Typen, Wertebereiche, ungültige Konvertierungen und null Werte; Metadaten-/Pan-Fixtures prüfen feldweise Typzuordnung.
- PDI-Metadaten- und Pan-Fixtures prüfen Step-Registrierung, XML-Konfiguration, Einzelknotenmodus ohne Eingang und Eingangszeilenmodus. Ein sicherer Browse-/Write-/Readback-Lauf nutzt ausschließlich einen explizit beschreibbaren Simulator-Knoten.
- Build und headless Tests belegen keine Interoperabilität mit allen OPC-UA-Servern. Der Nutzer bestätigte den Einzelknoten-Browse im Spoon auf Linux/PDI 9.4; Speichern und Wiederöffnen einer Transformation mit dem neuen Modus sowie eine Windows-Spoon-Prüfung bleiben offen.
