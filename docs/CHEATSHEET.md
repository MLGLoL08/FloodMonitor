# Cheatsheet für das Abgabegespräch

## 1. Was sind die Hauptmerkmale von JSON?

JSON ist ein textbasiertes Austauschformat. Objekte enthalten benannte Felder, Arrays enthalten geordnete Werte. Die Werte können Objekte, Arrays, Strings, Zahlen, Boolesche Werte oder `null` sein. Schlüssel und Strings stehen in doppelten Anführungszeichen. Für offene Systeme ist UTF-8 vorgeschrieben. In FloodMonitor ist die Stationsliste beispielsweise ein Array von Objekten. [RFC 8259, Abschnitte 2 bis 8](https://www.rfc-editor.org/rfc/rfc8259#section-2)

## 2. Was sind die Hauptmerkmale von XML?

XML ist eine textbasierte Auszeichnungssprache. Elemente bilden eine Hierarchie und können Text, weitere Elemente oder Attribute enthalten. Ein wohlgeformtes Dokument hat genau ein Wurzelelement, passende Start- und End-Tags und korrekt verschachtelte Elemente. Eine optionale Deklaration gibt unter anderem XML-Version und Zeichencodierung an. [W3C XML 1.0, Abschnitte 2 und 3](https://www.w3.org/TR/REC-xml/#sec-documents)

## 3. Wie entscheidet FloodMonitor über JSON oder XML?

Der Client sendet im Request-Header `Accept` die akzeptierten Antwortformate. Der Controller bietet `application/json` und `application/xml` an. Die Content Negotiation wählt anhand der Medienbereiche und ihrer Gewichtung ein Format, Jackson serialisiert die Java-Objekte und Spring setzt den Response-Header `Content-Type`. Ohne Vorgabe antwortet die API mit JSON. Wenn beide Formate ausgeschlossen sind, gibt sie `406` zurück. [RFC 9110, Abschnitt 12.5.1](https://www.rfc-editor.org/rfc/rfc9110#section-12.5.1) · [Spring MVC Content Negotiation](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-config/content-negotiation.html) · [ApiWebConfiguration.java](../src/main/java/com/example/floodmonitor/config/ApiWebConfiguration.java)

## 4. Was zeichnet ein REST-Interface aus?

REST ist ein Architekturstil mit einer einheitlichen Schnittstelle, zustandslosen Anfragen und klar getrennten Client- und Serverrollen. Zu den weiteren Vorgaben zählen deklarierte Cachebarkeit, ein Schichtenmodell und Hypermedia als Grundlage für Zustandsübergänge. Bei einer JSON- oder XML-API sind die gelieferten Dokumente Repräsentationen der Ressourcen. REST-Schnittstellen über HTTP sind verbreitet, weil Clients bekannte Methoden, Header und Statuscodes verwenden können und die gleichen Ressourcen unabhängig von Sprache oder Plattform ansprechen. [Fielding, Kapitel 5](https://ics.uci.edu/~fielding/pubs/dissertation/rest_arch_style.htm) · [RFC 9110, Abschnitt 3](https://www.rfc-editor.org/rfc/rfc9110#section-3)

## 5. Worin unterscheiden sich GET, POST, PUT und PATCH?

| Methode | Zweck | HTTP-Eigenschaft |
|---|---|---|
| `GET` | Repräsentation einer Ressource abrufen | Sicher und idempotent |
| `POST` | Den Inhalt gemäß der Zielressource verarbeiten, etwa einen neuen Eintrag in einer Sammlung anlegen | Im Allgemeinen weder sicher noch idempotent |
| `PUT` | Die Ressource unter der angegebenen URL mit der mitgesendeten Repräsentation anlegen oder vollständig ersetzen | Idempotent |
| `PATCH` | Eine Menge von Änderungen auf eine Ressource anwenden | Idempotenz hängt von den konkreten Änderungen ab |

Idempotent heißt, dass die beabsichtigte Wirkung mehrerer gleicher Aufrufe derjenigen eines einzelnen Aufrufs entspricht. [RFC 9110, Abschnitte 9.2 und 9.3](https://www.rfc-editor.org/rfc/rfc9110#section-9) · [RFC 5789, Abschnitt 2](https://www.rfc-editor.org/rfc/rfc5789#section-2)

## 6. Wo füge ich eine neue Methode oder einen Pfad hinzu?

Im Controller ergänzt man ein Mapping wie `@GetMapping` oder `@PostMapping` mit Pfad, Parametern, Body und passendem Rückgabetyp. Neue Geschäftslogik gehört in den Service und neuer Datenzugriff ins Repository. Für neue Datenstrukturen ergänzt man Models oder DTOs. Anschließend passt man OpenAPI und die Tests an. Der Client braucht eine Änderung, wenn er die neue Route nutzt. [Spring MVC Request Mapping](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-requestmapping.html) · [StationController.java](../src/main/java/com/example/floodmonitor/controller/StationController.java) · [openapi.yaml](../src/main/resources/static/openapi.yaml)

## 7. Wie hängen OpenAPI und Swagger zusammen?

OpenAPI ist eine Spezifikation zur maschinenlesbaren Beschreibung von HTTP-APIs. Eine OpenAPI-Datei beschreibt unter anderem Routen, Methoden, Parameter, Antwortformate und Authentifizierung. Swagger bezeichnet heute Werkzeuge rund um diese Spezifikation. Swagger UI zeigt beispielsweise eine OpenAPI-Datei als interaktive Dokumentation an. Historisch war Swagger auch der Name der Spezifikation, aus der OpenAPI hervorging. [OpenAPI-Spezifikation 3.0.3](https://spec.openapis.org/oas/v3.0.3.html) · [Swagger Open Source Tools](https://swagger.io/tools/)

## 8. Wo liegt der Fehler im Beispiel mit `@GetMapping("/stations/add")`?

Die Methode speichert mit `stationService.save(...)` eine neue Station. GET hat nach HTTP eine sichere Semantik. Browser und andere Clients können einen GET-Link vorab laden oder automatisch abrufen. Damit könnten sie über das Beispiel unbeabsichtigt Stationen anlegen. Ein hypothetischer Schreibendpunkt würde dafür `POST /api/v1/stations` verwenden, die Eingabe aus einem Request-Body validieren und bei Erfolg `201 Created` mit der URL der neuen Station im `Location`-Header antworten. [RFC 9110, Abschnitte 9.2.1, 9.3.3 und 15.3.2](https://www.rfc-editor.org/rfc/rfc9110#section-9.2.1) · [Spring MVC Request Mapping](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-requestmapping.html)
