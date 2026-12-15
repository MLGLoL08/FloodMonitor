# Architektur und Datenmodell

Spring Boot verwaltet die gemeinsame Fachlogik und den Lebenszyklus beider Server. Der Browser lädt HTML, CSS, JavaScript und jQuery aus der Spring-Boot-Anwendung. Er sendet AJAX-Anfragen an `/api/v1`. Die Python-CLI spricht direkt mit dem gRPC-Dienst über HTTP/2.

```mermaid
flowchart LR
    Browser -->|JSON oder XML, 8080| REST[StationController]
    CLI[Python-CLI] -->|Protobuf, 9090| RPC[FloodGrpcService]
    RPC --> Service[StationService]
    REST --> Service
    Service --> Stations[StationRepository]
    Service --> History[MeasurementRepository]
    Simulation[SimulationService] --> Stations
    Simulation --> Warning[WarningService]
    Simulation -->|save| History
    History -->|neue Werte| Filter[Listener im StationService]
    Filter --> Stream[MeasurementStream]
    Stream -->|gRPC-Stream| CLI
```

| Bereich | Zuständigkeit |
|---|---|
| `model` | Unveränderliche Java-Records und Enums für Stationen, Messungen, Warnungen und Statistik |
| `repository` | Stationsstammdaten und zeitlich sortierte Messhistorie im Arbeitsspeicher |
| `service` | Simulation, Warnschwellen, Abfragen, Filter und Statistik |
| `controller` | Zuordnung von HTTP-Methode, Pfad und Parametern zu Service-Aufrufen |
| `error` | Fachliche Fehlerarten und Übersetzung in HTTP-Antworten für REST |
| `src/main/proto` | Gemeinsames versioniertes Schema für Java und Python |
| `grpc` | Netty-Server, Methoden, Mapper, gRPC-Statuscodes und Versand neuer Werte |
| `client/flood.py` | Argumente, generierte Stubs, Ausgabe und Abbruch der Python-CLI |
| `config` | JSON als Standardformat und die Formatwahl über den HTTP-Header `Accept` |
| `resources/static` | Webclient und veröffentlichte OpenAPI-Beschreibung |

Der Scheduler ruft den `SimulationService` auf. Dieser liest die aktiven Stationen und deren letzte Messwerte, berechnet neue Werte und schreibt sie in das `MeasurementRepository`. Der `StationController` liest über den `StationService` aus beiden Repositories. Eine Abfrage löst keine neue Messung aus.

## Datenmodell

| Typ | Felder und Zusammenhang |
|---|---|
| `Station` | `id`, `name`, `river`, `location`, `normalWaterLevel`, `warningWaterLevel`, `criticalWaterLevel`, `isActive`. Alle drei Pegel werden in cm gespeichert. |
| `Location` | `latitude` und `longitude` in Dezimalgrad |
| `Measurement` | `stationId`, `timestamp`, `waterLevel` (cm), `flowRate` (m³/s), `rainfall` (mm/h), `temperature` (°C), `batteryLevel` (%), `status`, `warningLevel` |
| `StationStatus` | `ONLINE`, `MAINTENANCE`, `OFFLINE` |
| `WarningLevel` | `NORMAL`, `WARNING`, `CRITICAL`, `UNKNOWN` |
| `Alert` | Stationskennung, Stationsname, Fluss, Zeitpunkt, Pegel und Warnstufe der aktuellen Warnung |
| `MeasurementStatistics` | Pegelminimum, Pegelmaximum, Mittelwerte für Pegel und Durchfluss, Summe der Niederschlagsraten und Zähler |

Eine Station kann mehrere Messungen besitzen. Jede Messung verweist über `stationId` auf genau eine Station und speichert ihren UTC-Zeitpunkt als `Instant`. Pro Station werden höchstens 10.000 Messungen gehalten. Bei einem Neustart beginnt die Historie mit den ersten neuen Messungen.

Die fünf Stations-IDs lauten `ST-001` bis `ST-005`. Die bisherigen numerischen IDs funktionieren als Aliase in Anfragen. Innsbruck ist als inaktive Beispielstation eingerichtet.

## Mapping und Speicherung

Die Records in `com.example.floodmonitor.model` gehören zur Fachlogik. Die generierten Klassen liegen in `com.example.floodmonitor.proto.v1`. Der [FloodMapper](../src/main/java/com/example/floodmonitor/grpc/FloodMapper.java) übernimmt Stammdaten mit verschachtelter Location und alle neun Messfelder in ihren ursprünglichen Einheiten. Er überträgt `Instant` als Sekunden seit der Unix-Epoche plus Nanosekunden und validiert eingehende Timestamps vor der Umwandlung. Filter für beide Schnittstellen nutzen dieselben Zeit- und Limitprüfungen in `MeasurementFilter`.

| Domäne | Protobuf | Bedeutung |
|---|---|---|
| `NORMAL`, `WARNING`, `CRITICAL` | Gleichnamig mit Präfix `WARNING_LEVEL_`, Werte 1 bis 3 | Einstufung am Messzeitpunkt |
| `UNKNOWN` | `WARNING_LEVEL_UNKNOWN = 4` | Keine aktuelle gültige Einstufung |
| `ONLINE`, `MAINTENANCE`, `OFFLINE` | Gleichnamig mit Präfix `STATION_STATUS_`, Werte 1 bis 3 | Technischer Zustand |
| Kein Domänenwert | Beide `*_UNSPECIFIED = 0` | Platzhalter des Protokolls, als expliziter Warnfilter unzulässig |

Die Stationsliste ist unveränderlich. Das Repository synchronisiert Lesezugriffe, Speicherung und Listener-Registrierung. Eine Kopie der Historie erlaubt Filterung außerhalb der Sperre. Eine `CopyOnWriteArrayList` erlaubt das Abmelden während der Benachrichtigung. Der Listener prüft die kanonische Stations-ID und die Warnstufe, bevor er den Wert zum Versand einreiht. Vier gemeinsame Worker bedienen die Abos. [Stream und Ressourcenfreigabe](GRPC.md)

## Vergleich mit GK71

| Fall | REST in GK71 | gRPC in GK72 |
|---|---|---|
| Stationssuche | GET mit Query-Parametern, JSON oder XML | `ListStations` mit typisierten optionalen Feldern |
| Letzte Messung | Nur aktuelle gültige Messung, sonst HTTP 204 bei bekannter Station | Letzte gespeicherte Messung, `NOT_FOUND` bei fehlenden Daten |
| Warnungen | Kompakte Ansicht mit Stationsname und Fluss | Vollständige Messung mit Durchfluss, Akku und Status |
| Aktualisierung | Webclient prüft bei aktivierter Automatik alle zehn Sekunden | Ein Abo liefert ab Registrierung jeden passenden neuen Wert |
| Statistik | Eigener REST-Endpunkt | Die sechs geforderten RPCs decken Stationen, Messwerte und Warnungen ab |

Bei einer Simulation im Sekundentakt können zwischen zwei Aktualisierungen des Webclients mehrere Messungen liegen. Der Stream stellt sie fortlaufend zu. Beim Wiederverbinden hat das neue Abo keine Historie. Fehlende Zeiträume kann der Client über `ListMeasurements` abfragen. REST eignet sich weiter für die interaktive Browseransicht und die OpenAPI-Werkzeuge. Für die Python-Auswertung erleichtert der gemeinsame Vertrag die Typprüfung und die sprachübergreifende Verarbeitung.
