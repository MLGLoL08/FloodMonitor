# Umsetzungsprotokoll · DEZSYS_GK72_FLOODMONITOR_GRPC

**15. Dezember 2026** · [Projekt auf GitHub](https://github.com/MLGLoL08/FloodMonitor/tree/gRPC) · Ausgangspunkt war der GK71-Stand `66ab31e`.

## Arbeitsschritte

| Schritt | Umsetzung und Prüfung |
|---|---|
| 1. Bestand untersuchen | Modelle, Repositories, Simulation, REST-Controller und Tests gelesen. Die fünf Stationen, der Scheduler, die Grenzwerte und das Zeitfenster von drei Intervallen decken die fachlichen Grundlagen ab. |
| 2. Vertrag erstellen | `f80c1fb` definiert `floodmonitor.v1`, sechs RPCs, die Request- und Response-Typen sowie präfixierte Enums. Optionale Filter erhalten Präsenz. |
| 3. Generierung integrieren | Im selben Commit das Protobuf-Plugin und gRPC Java eingebunden. Für Python erstellt Gradle eine virtuelle Umgebung und ruft dort `grpc_tools.protoc` auf. `./gradlew generatePython compileJava` erzeugte beide Sprachbindungen. |
| 4. Fachlogik teilen | `dcecf82` verlagert die Bereichsprüfung in den Konstruktor von `MeasurementFilter`. Gemeinsame Fehlerarten ersetzen HTTP-Ausnahmen im Service. Beide Schnittstellen nutzen dieselbe Auswahl für Alerts. Die bestehenden Tests blieben grün. |
| 5. Speichern und Abonnieren verbinden | Im Repository einen synchronisierten Registrierungspunkt für Listener ergänzt. Ein gespeicherter Wert geht an die bereits registrierten Abos. Der bestehende Scheduler erzeugt alle Werte. |
| 6. gRPC-Server starten | `b186906` ergänzt Netty, die Spring-Konfiguration für Adresse und Port sowie die Abschaltung. Die REST-Tests verwenden für gRPC einen freien Port. |
| 7. Nachrichten umwandeln | Der Mapper übernimmt Stationsdaten, Einheiten, Status, Warnstufe und Sekunden samt Nanosekunden. Ungültige Timestamps und Enum-Zahlen werden vor der Abfrage abgefangen. |
| 8. Aufrufe implementieren | Die fünf Unary-Methoden delegieren an `StationService`. `GrpcErrors` bildet Ausnahmen auf Statuscodes ab. Der Stream filtert vor dem Einreihen und berücksichtigt die Sendebereitschaft. |
| 9. Integration testen | `060e756` prüft die Kommunikation über generierte Stubs. Eine feste Uhr und direkt gespeicherte Messungen machen die Tests reproduzierbar. Zwei gleichzeitige Empfänger prüfen gemeinsame Daten und getrennte Abbrüche. |
| 10. Python-CLI umsetzen | `cf1ec37` ergänzt sechs Kommandos, Zeitfilter, formatierte Ausgabe, Fehlertexte und Fristen. Bei mehreren Stations-IDs verwendet die CLI denselben synchronen Channel. Für das Live-Abo kommt `grpc.aio` zum Einsatz. |
| 11. Zusammenspiel prüfen | Java-JAR mit 1000 ms Intervall gestartet. Alle Befehle gegen Port 9090 ausgeführt. Drei neue Werte empfangen, einen weiteren Stream mit Strg+C beendet und anschließend erneut Alerts abgefragt. Die inaktive Station löste wie erwartet die gesetzte Deadline aus. [Konsolenausgaben](GRPC.md) |
| 12. Abgabe prüfen | Den Branch frisch in ein temporäres Verzeichnis geklont. `./gradlew clean build` erzeugte Klassen, Stubs, Python-Umgebung und JAR. README, Architektur, API-Referenz, Cheatsheet und Prompt-Protokoll ergänzt. |

## Aufgetretene Probleme und Entscheidungen

- **Build-Umgebung.** Die Standardshell verwendete JDK 26. Für den vorhandenen Gradle Wrapper 8.7 wurde JDK 21 über `JAVA_HOME` gewählt. Der erste Build scheiterte außerdem am gesperrten Gradle-Cache. Mit freigegebenem Zugriff auf Cache und Paketquellen lief die Generierung durch.
- **Lokale Verbindung.** In der eingeschränkten Ausführungsumgebung konnte der Testserver keinen lokalen Port öffnen. Auch der erste Clientversuch ergab `UNAVAILABLE`. Mit lokalem Netzwerkzugriff für Server und CLI funktionierte die Kommunikation über `127.0.0.1`.
- **Aktuell oder zuletzt gespeichert.** Die bisherige REST-Methode blendet veraltete Messwerte aus. Für gRPC liest `latestStored` den letzten gespeicherten Wert. Die effektive Warnstufe wechselt bei veralteten Daten zu `UNKNOWN`. Dadurch kann die letzte Messung historisch kritisch sein, während die aktuelle Alert-Liste leer ist.
- **Langsame Leser.** Ein separater Sender pro aktivem Versand verhindert parallele Schreibzugriffe auf denselben Observer. Der Test entzieht einem Empfänger die Lesefreigabe. Der 33. Wert überschreitet die Kapazität und beendet das Abo mit `RESOURCE_EXHAUSTED`.
- **Python-Schlüsselwort.** Das Proto-Feld `from` kollidiert mit der Python-Syntax. Die CLI übergibt es als Schlüssel eines Dictionaries und verwendet intern `args.start`.

## Rückwärtskompatibilität demonstrieren

Die ursprüngliche Form von `ListStationsResponse` lässt sich mit nur einem Feld ausdrücken. Die Erweiterung liefert zusätzlich den Zeitpunkt, zu dem der Server die Liste erstellt hat.

```diff
 message ListStationsResponse {
   repeated Station stations = 1;
+  google.protobuf.Timestamp generated_at = 2;
 }
```

Der [Kompatibilitätstest](../src/test/java/com/example/floodmonitor/grpc/FloodGrpcTest.java) erstellt aus dem Deskriptor eine ältere Schemaansicht ohne Feld 2. Er liest eine echte neue RPC-Antwort damit ein. Alle fünf Stationen bleiben lesbar und Feld 2 landet bei den unbekannten Feldern. Anschließend entfernt er die unbekannten Daten und liest die alten Bytes mit der neuen Klasse. Die Liste ist identisch und `hasGeneratedAt()` liefert `false`. Damit sind beide Leserichtungen für das binäre Format geprüft. [Protobuf-Schemaänderungen](https://protobuf.dev/programming-guides/proto3/)

```bash
./gradlew test --tests '*FloodGrpcTest.olderSchemaCanReadStationListWithoutGeneratedAt'
```

## Testergebnis und Reflexion

| Testklasse | Fälle | Schwerpunkte |
|---|---:|---|
| `FloodGrpcTest` | 16 | Sechs RPCs, Präsenz, Filter, Grenzen, Fehler, exakte Zeitstempel, Abbruch, Überlauf, Fristen und kompatible Erweiterung |
| `StationApiTest` | 18 | REST mit JSON und XML, Filter, Statistik, Fehlermeldungen |
| `WarningServiceTest` | 6 | Schwellen einschließlich Gleichheit, negativer Pegel und NaN |
| `SimulationServiceTest` | 1 | Folgemessungen, Batterie, Pegel, Durchfluss und übersprungene Stationen |
| **Gesamt** | **41** | **Alle erfolgreich, keine übersprungen** |

Die Trennung von Messhistorie und aktueller Bewertung war für die Wiederverwendung entscheidend. Beim Streaming lag der größte zusätzliche Aufwand in der Verwaltung der Abos. Ein Test mit zwei Empfängern zeigt, dass ein einzelner Abbruch die übrigen Empfänger und die Messwertquelle weiterlaufen lässt. Die In-Process-Tests prüfen die RPC-Semantik. Der separate Lauf mit Python und Netty prüft zusätzlich die Sprachgrenze und den HTTP/2-Transport.
