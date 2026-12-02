# Plan: OData-Input für PDI

**Status:** Idee / Erkundung – noch keine Implementierungsfreigabe
**Stand:** 2. Dezember 2026

## Ziel

OData-Daten als typisierte PDI-Zeilen in Transformationen einlesen können. Das allgemeine REST Client Step soll dabei unverändert bleiben. Wenn sich ein eigener Step als sinnvoll erweist, soll er als klar abgegrenzte Integration entwickelt und ausgeliefert werden.

## Anlass und aktueller Kenntnisstand

Der Nutzer hat versucht, einen OData-Service mit dem in PDI 9.4 vorhandenen REST Client Step aufzurufen. Dieser Aufruf schlägt fehl; derselbe Service lässt sich aus R aufrufen. Die konkrete Ursache ist bislang unbekannt. Es liegen hier noch keine bereinigte Request-/Response-Gegenüberstellung und keine vollständige Fehlermeldung vor.

Der REST Client Step ist für allgemeine REST-Aufrufe gedacht. Die Pentaho-Dokumentation beschreibt unter anderem URL und HTTP-Methode sowie Ausgabefelder für Antwort, HTTP-Status und Response-Header. OData ist ebenfalls HTTP-basiert, definiert aber zusätzliche Konventionen: Abfragen wie `$select` und `$filter`, ein Metadatenmodell unter `$metadata`, versionierte JSON-Formate und mögliche Teilergebnisse mit einem `nextLink` zur nächsten Seite. Deshalb kann ein einfacher REST-Aufruf zwar eine Antwort erhalten, ohne daraus automatisch einen robusten OData-Input mit typisierten Zeilen und vollständigem Paging zu machen.

Diese Unterschiede begründen die Erkundung, beweisen aber noch nicht, dass der vorhandene REST Step die konkrete Verbindung nicht bewältigen kann. Die Dokumentation verweist aktuell auf Pentaho 9.3, weil kein entsprechender 9.4-Seitentreffer verfügbar war; Verhalten und Optionen müssen an der installierten PDI-9.4.0.0-343-Installation geprüft werden.

## Empfehlung

Das allgemeine REST Client Step nicht ändern. Zuerst ermitteln, ob der konkrete Fehler durch Konfiguration oder durch fehlende OData-Funktionen entsteht. Wenn der REST Step mit passender URL, Authentifizierung und Headern erfolgreich antwortet und die verbleibende Arbeit mit vorhandenen PDI-Schritten sauber lösbar ist, braucht es möglicherweise kein neues Plugin.

Wenn sich zeigt, dass Metadatenauflösung, OData-Paging, Datentypen oder Authentifizierung wiederholt manuell nachgebaut werden müssen, ist ein eigener OData-Input-Step eine sinnvolle, isolierte Lösung. Die Entscheidung für ein eigenes Plugin und dessen Platz im Repository fällt nach dieser Erkundung. Dieser Vorschlag ändert weder den REST Step noch das OPC-UA-Plugin.

## Erkundung vor einer Implementierung

1. Einen erfolgreichen Aufruf aus R und einen fehlgeschlagenen PDI-Aufruf auf derselben Maschine vergleichen. Dokumentieren: HTTP-Methode, bereinigte URL, Authentifizierungsart, relevante Header, HTTP-Status, Content-Type und bereinigte Antwortstruktur. Keine Zugangsdaten oder vertraulichen Nutzdaten übernehmen.
   Sobald der Nutzer das funktionierende R-Programm bereitstellt, daraus die konkreten Request- und Parsing-Anforderungen ableiten und mit den Möglichkeiten des installierten PDI-REST-Steps vergleichen.
2. OData-Version und Service-Metadaten feststellen: Service Root, Erreichbarkeit von `$metadata`, Entity Sets und verwendete JSON-Form.
3. Im installierten PDI-9.4-REST-Step prüfen, ob URL inklusive OData-Query-Optionen, erforderliche Header, Authentifizierung, TLS/Proxy, Statuscode und Antwortinhalt korrekt konfiguriert sind. Erst Request und HTTP-Status voneinander unterscheiden, bevor eine JSON-Verarbeitungsursache angenommen wird.
4. Mit einem kleinen reproduzierbaren Transformationsbeispiel zuerst die Verbindung und danach die Zerlegung der Antwort testen. Dabei prüfen, ob die Daten in einer `value`-Collection (OData 4.x) oder einer anderen Versionsform wie `d/results` vorliegen und ob eine Fortsetzungs-URL geliefert wird.
5. Ergebnis festhalten: bestehender REST-Step ausreichend, Workaround mit Standardsteps ausreichend, oder konkrete Lücke rechtfertigt einen dedizierten OData-Input-Step.

## Möglicher Umfang eines ersten Steps

Der Umfang wird erst nach der Erkundung festgelegt. Als Kandidat für ein MVP:

- lesende HTTP-GET-Aufrufe gegen ein festgelegtes OData-Versionsprofil;
- Auswahl eines Entity Sets und konfigurierbare OData-Query-Optionen wie `$select`, `$filter`, `$orderby`, `$top` und `$expand`;
- benötigte Header und Authentifizierung für den zuerst bestätigten Zielservice;
- Verarbeitung der Entity-Collection zu PDI-Zeilen und nachvollziehbare Überführung der unterstützten OData-Datentypen;
- automatisches Folgen der serverseitig gelieferten nächsten Seite mit Abbruch-/Fehlergrenzen;
- klare Diagnose von HTTP-Status, Authentifizierung, TLS, ungültigem OData-Payload und Paging-Fehlern, ohne Secrets in Logs zu schreiben;
- Tests mit synthetischen OData-v2- oder OData-v4-Antworten entsprechend der im Erkundungsschritt nachgewiesenen Zielversion.

Schreibende OData-Operationen, Batch-Requests, Delta-Abfragen und mehrere Authentifizierungsverfahren sind nicht automatisch Teil des MVP. Sie brauchen eine eigene Begründung und Tests.

## Offene Fragen

- Welche OData-Version verwendet der konkrete Service?
- Was ist die bereinigte vollständige Fehlermeldung aus PDI, einschließlich HTTP-Status, falls eine HTTP-Antwort eintrifft?
- Welche Authentifizierung nutzt der erfolgreiche R-Aufruf (zum Beispiel Basic, OAuth2/Bearer oder Cookies), und wie unterscheiden sich dessen Header vom REST-Step?
- Kann PDI den Service Root und `$metadata` erreichen, oder scheitert bereits der Transport beziehungsweise Login?
- Gibt der Dienst JSON mit `value`, `@odata.nextLink`, `d/results`, einer abweichenden Form oder XML zurück?
- Soll die erste Version nur lesen, oder gibt es bereits einen konkreten Bedarf für Create/Update/Delete?
- Ist das Ziel eine einzelne Transformation oder ein wiederverwendbares Plugin für mehrere OData-Services?

## Vorläufige Abnahmekriterien für einen Prototyp

- Der erste verwendete OData-Service ist anhand einer anonymisierten Fixture oder eines zugänglichen Testsystems reproduzierbar.
- Service Root und Metadaten können mit der unterstützten Authentifizierung geladen werden.
- Mindestens eine Entity Collection wird mit erwarteten Feldern und Datentypen als PDI-Zeilen ausgegeben.
- Eine mehrseitige Antwort wird vollständig und ohne doppelte oder fehlende Datensätze verarbeitet.
- Fehler zeigen die entscheidenden Diagnoseinformationen, ohne Zugangsdaten oder Tokens offenzulegen.
- Build, Plugin-Laden in PDI 9.4, Transformation und Pan-Test sind nach der Projektstrategie sowohl unter Windows als auch unter Linux nachgewiesen.

## Referenzen

- [Pentaho REST Client Step, PDI 9.3-Dokumentation](https://docs.pentaho.com/pdia-data-integration/9.3-data-integration/pdi-transformation-steps-reference-overview/rest-client-step)
- [Pentaho REST Client: allgemeine Optionen](https://docs.pentaho.com/pdia-data-integration/9.3-data-integration/pdi-transformation-steps-reference-overview/rest-client-step/options-rest-client/general-tab)
- [OData 4.01: URL Conventions](https://docs.oasis-open.org/odata/odata/v4.01/odata-v4.01-part2-url-conventions.html)
- [OData 4.01: JSON Format](https://docs.oasis-open.org/odata/odata-json-format/v4.01/odata-json-format-v4.01.html)
