# Architektur und Datenmodell

Der Browser lädt HTML, CSS, JavaScript und jQuery aus derselben Spring-Boot-Anwendung, die auch die API bereitstellt. Der Webclient sendet AJAX-Anfragen an `/api/v1` und rendert JSON und XML mit denselben Anzeigefunktionen.

| Bereich | Zuständigkeit |
|---|---|
| `model` | Unveränderliche Java-Records und Enums für Stationen, Messungen, Warnungen und Statistik |
| `repository` | Stationsstammdaten und zeitlich sortierte Messhistorie im Arbeitsspeicher |
| `service` | Simulation, Warnschwellen, Abfragen, Filter und Statistik |
| `controller` | Zuordnung von HTTP-Methode, Pfad und Parametern zu Service-Aufrufen |
| `error` | Einheitliche Fehlerantworten mit HTTP-Status und einer Meldung |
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
