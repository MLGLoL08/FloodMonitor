# GK72 · Cheatsheet für das Abgabegespräch

## 1. Was ist gRPC und wie unterscheidet es sich von unserer REST-API?

gRPC ist ein Framework für typisierte Aufrufe über Prozess- und Sprachgrenzen hinweg. Der Python-Client ruft am Stub etwa `GetStation(request)` auf. Die Laufzeit serialisiert die Anfrage, überträgt sie zum Java-Dienst und liefert die Antwort oder einen RPC-Fehler. Bei GK71 schickt der Browser `GET /api/v1/stations/ST-001` und wählt JSON oder XML über `Accept`. In GK72 beschreibt ein gemeinsamer Vertrag Methoden, Datentypen und Streaming. [gRPC-Grundlagen](https://grpc.io/docs/what-is-grpc/core-concepts/) · [REST-API des Projekts](API.md)

## 2. Welche Rolle spielt HTTP/2?

Ein nativer gRPC-Aufruf läuft hier in einem HTTP/2-Stream. Über eine Verbindung können mehrere RPCs gleichzeitig laufen. Header transportieren Metadaten, Datenframes die längenpräfixierten Nachrichten und Trailer üblicherweise den abschließenden gRPC-Status. Flusskontrolle begrenzt die Datenübertragung. Der Anwendungspuffer für noch ausstehende Messwerte braucht trotzdem eine eigene Grenze. [gRPC über HTTP/2](https://github.com/grpc/grpc/blob/master/doc/PROTOCOL-HTTP2.md) · [HTTP/2, RFC 9113](https://www.rfc-editor.org/rfc/rfc9113.html) · [Flow Control](https://grpc.io/docs/guides/flow-control/)

## 3. Was sind Protocol Buffers und wozu dient die Proto-Datei?

Protocol Buffers beschreiben strukturierte Daten sprachunabhängig und kodieren sie binär. Die Datei enthält Pakete, Nachrichten, Feldtypen und -nummern, Enums sowie die RPC-Signaturen. Aus demselben Schema entstehen passende Java- und Python-Typen. Beispiel im Projekt ist `Measurement.timestamp` als `google.protobuf.Timestamp` mit Sekunden und Nanosekunden. [Proto3-Sprachleitfaden](https://protobuf.dev/programming-guides/proto3/) · [Vertrag](../src/main/proto/flood_monitor.proto)

## 4. Was wird in Java generiert und was schreiben wir selbst?

`protoc` erzeugt Nachrichten, Builder, Enums und Deskriptoren. Das gRPC-Plugin erzeugt `FloodMonitorServiceGrpc` mit der Serverbasisklasse `FloodMonitorServiceImplBase` sowie Client-Stubs. `FloodGrpcService` implementiert die Methoden. Serverstart, Validierung, Mapping, Simulation, Fachlogik, Fehlerbehandlung und Verwaltung der Abos sind handgeschrieben. [Java-Codegenerierung](https://grpc.io/docs/languages/java/generated-code/) · [Java-Implementierung](../src/main/java/com/example/floodmonitor/grpc/)

## 5. Wie unterscheiden sich die vier RPC-Typen?

| Typ | Client sendet | Server sendet | Beispiel |
|---|---|---|---|
| Unary | Eine Anfrage | Eine Antwort | `GetStation` |
| Server-Streaming | Eine Anfrage | Eine Folge von Antworten | `SubscribeMeasurements` |
| Client-Streaming | Eine Folge von Anfragen | Eine Antwort | Denkbare Sammelübertragung einer Station mit Abschlussbestätigung |
| Bidirektional | Eine Folge von Anfragen | Unabhängige Folge von Antworten | Denkbarer Austausch von Messwerten und Steuerbefehlen |

Innerhalb jeder Richtung bleibt die Nachrichtenreihenfolge erhalten. Im FloodMonitor sind die ersten beiden Typen implementiert. [RPC-Typen und Lebenszyklus](https://grpc.io/docs/what-is-grpc/core-concepts/)

## 6. Warum müssen Feldnummern stabil bleiben?

Der Binärstrom identifiziert ein Feld durch die Nummer und den Drahttyp. Würde Feld 3 in `Measurement` von Pegel zu Temperatur umgedeutet, könnte ein älterer Client die Temperatur als Pegel anzeigen. Neue Felder bekommen freie Nummern. Entfernte Nummern und Namen sollte man mit `reserved` gegen Wiederverwendung sperren. [Feldnummern und Schemaänderungen](https://protobuf.dev/programming-guides/proto3/)

## 7. Wie unterscheidet sich ein ausgelassenes Feld vom Standardwert?

Bei impliziter Präsenz eines proto3-`bool` liefern beide Fälle `false`. Mit `optional bool is_active` gibt es zusätzlich `hasIsActive()` in Java und `HasField("is_active")` in Python. Fehlend lässt alle Stationen zu, explizites `false` nur die inaktiven. Nachrichtentypen wie `Timestamp` besitzen bereits Präsenz. Auch `oneof` kann die gesetzte Alternative ausdrücken. [Field Presence](https://protobuf.dev/programming-guides/field_presence/)

## 8. Wie unterscheiden sich gRPC- und HTTP-Statuscodes?

HTTP beschreibt das Resultat einer HTTP-Anfrage, etwa 404 für eine unbekannte Ressource. gRPC gibt jedem Aufruf einen eigenen Abschlussstatus mit optionaler Beschreibung. Ein korrekt transportierter HTTP/2-Aufruf kann HTTP 200 und im Trailer `grpc-status: 5` für `NOT_FOUND` enthalten. Ein leeres Suchergebnis liefert hier `OK`, eine unbekannte Station bei `GetStation` liefert `NOT_FOUND`. [Statuscodes](https://grpc.io/docs/guides/status-codes/) · [Protokoll](https://github.com/grpc/grpc/blob/master/doc/PROTOCOL-HTTP2.md) · [HTTP-Statuscodes](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Status)

## 9. Wozu dienen Deadlines und Abbrüche?

Eine Deadline bestimmt den spätesten Zeitpunkt, bis zu dem der Client wartet. Ein Timeout ist die relative Zeit bis dahin. Bei Ablauf sieht der Client `DEADLINE_EXCEEDED`. Ein bewusster Abbruch signalisiert `CANCELLED`. Der Server muss darauf reagieren und laufende Arbeit beenden. Im Projekt entfernt der Handler das Abo und leert die Queue. Das ist besonders wichtig, wenn eine inaktive Station lange keine Werte liefert. [Deadlines](https://grpc.io/docs/guides/deadlines/) · [Abbruch](https://grpc.io/docs/guides/cancellation/)

## 10. Was machen Channel, Stub und Server-Interceptor?

- Der **Channel** verwaltet das Ziel und die Transportverbindungen. Die CLI nutzt ihn bei mehreren Stations-IDs erneut.
- Der **Stub** stellt typisierte Methoden bereit. Dieselbe generierte Python-Klasse arbeitet mit einem synchronen Channel blockierend und mit einem `grpc.aio`-Channel asynchron.
- Ein **Server-Interceptor** kann Aufrufe vor oder während der Verarbeitung für gemeinsame Aufgaben wie Logging oder Authentifizierung abfangen. Unsere Fehlerzuordnung übernimmt die gemeinsame Klasse `GrpcErrors`.

[gRPC-Konzepte](https://grpc.io/docs/what-is-grpc/core-concepts/) · [Python-Stubs](https://grpc.io/docs/languages/python/generated-code/) · [Interceptors](https://grpc.io/docs/guides/interceptors/)

## 11. Warum lässt sich die native API im Browser anders nutzen als REST?

Die üblichen Browser-APIs stellen JavaScript die für natives gRPC benötigte Kontrolle über HTTP/2-Frames und Trailer nur eingeschränkt zur Verfügung. gRPC-Web nutzt deshalb ein angepasstes Protokoll und typischerweise einen übersetzenden Proxy. Unser Browser verwendet weiterhin die REST-Endpunkte, während Python direkt mit dem gRPC-Port spricht. [gRPC-Web-Protokoll](https://github.com/grpc/grpc/blob/master/doc/PROTOCOL-WEB.md)

## 12. Was muss bei einem neuen RPC geändert werden?

Für eine `GetStatistics`-Methode wären Request, Response und RPC-Signatur zu ergänzen. Nach der Generierung würde die Java-Implementierung an `StationService.calculateStatistics` delegieren. Dazu kämen Mapping, Eingabeprüfung, Fehlerfälle, ein Python-Befehl, Stub-Tests und die API-Doku. Der Build generiert beide Sprachbindungen neu. Ein älterer Server beantwortet einen unbekannten RPC mit `UNIMPLEMENTED`. [Java-Referenz](https://grpc.io/docs/languages/java/generated-code/) · [Python-Referenz](https://grpc.io/docs/languages/python/generated-code/) · [Statuscodes](https://grpc.io/docs/guides/status-codes/)

## 13. Ist gRPC immer schneller oder geeigneter?

Nein. Bei vielen kleinen, häufigen Nachrichten können wiederverwendete Verbindungen, binäre Kodierung und der Wegfall regelmäßiger Abfragen helfen. Für den gelegentlichen Abruf einer Stationsliste im Browser ist HTTP mit JSON direkt nutzbar. Ein langer Stream bindet Ressourcen und braucht eine Strategie für langsame Empfänger und Verbindungsabbrüche.

Für einen fairen Vergleich müssen Datenmenge, Filter, Parallelität, Netzwerk, TLS und Kompression vergleichbar sein. Verbindungsaufbau separat messen, JVM aufwärmen und mehrere Läufe durchführen. Bei Unary-Aufrufen interessieren Durchsatz, Median und p95/p99-Latenz, CPU und übertragene Bytes. Beim Live-Vergleich zählen zusätzlich Zeit vom Speichern bis zur Anzeige, verpasste Zwischenwerte und Speicher pro Abo. Der Funktionstest dieses Projekts liefert keine Geschwindigkeitsmessung. [Performance-Empfehlungen](https://grpc.io/docs/guides/performance/) · [Benchmarking](https://grpc.io/docs/guides/benchmarking/)
