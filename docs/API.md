# REST-API

Basis-URL im lokalen Betrieb ist `http://localhost:8080/api/v1`. Alle unten aufgeführten Operationen sind öffentliche GET-Anfragen ohne Request-Body. Die OpenAPI-Spezifikation beschreibt die Parameter und Antwortschemata. [openapi.yaml](../src/main/resources/static/openapi.yaml)

| Route relativ zur Basis-URL | Optionale Query-Parameter | Ergebnis |
|---|---|---|
| `GET /stations` | `river`, `isActive`, `warningLevel` | Stammdaten der passenden Stationen |
| `GET /stations/{stationId}` | | Stammdaten einer Station |
| `GET /stations/{stationId}/measurements/latest` | | Aktuellste gültige Messung, sonst `204` |
| `GET /stations/{stationId}/measurements` | `from`, `to`, `limit`, `warningLevel` | Passende historische Messungen, neueste zuerst |
| `GET /stations/{stationId}/statistics` | `from`, `to` | Statistik über alle historischen Messwerte im Zeitraum |
| `GET /alerts` | `river`, `warningLevel` | Aktuelle Meldungen der Stufen `WARNING` und `CRITICAL` |

Die Zeitgrenzen sind inklusiv und erwarten ISO-8601-Zeitpunkte mit Zeitzone. `limit` akzeptiert ganze Zahlen von 1 bis 1.000 und ist standardmäßig 100. Mehrere Filter werden gemeinsam angewendet. Beim Warnstufenfilter der Stationsliste erhalten Stationen ohne aktuelle gültige Messung die Stufe `UNKNOWN`.

Die Statistik zählt `WARNING` und `CRITICAL` getrennt. `rainfallSum` addiert die Niederschlagsraten der Messwerte in mm/h. Der Wert entspricht der Summe der Stichproben. Bei leerem Zeitraum sind die Zähler und die Summe 0. Minimum, Maximum und Mittelwerte stehen in JSON auf `null` und in XML als leere Elemente.

## Anfragen im Terminal

```bash
api=http://localhost:8080/api/v1
curl -i "$api/stations?river=Donau&isActive=true"
curl -i -H 'Accept: application/json' "$api/stations/ST-001/measurements/latest"
curl -i -H 'Accept: application/xml' "$api/stations/ST-001/measurements/latest"
curl -i -H 'Accept: application/xml' "$api/stations/ST-001/measurements?limit=5&warningLevel=NORMAL"
curl -i "$api/stations/ST-001/statistics"
curl -i "$api/alerts?river=Donau&warningLevel=CRITICAL"
```

Diese Anfrage zeigt die Datumsfilter. Die Beispieldaten liegen im Mai 2026. Setze für einen Treffer den Zeitraum auf die Laufzeit deiner lokalen Simulation.

```bash
curl -i -G "$api/stations/ST-001/measurements" \
    --data-urlencode 'from=2026-05-01T08:00:00Z' \
    --data-urlencode 'to=2026-05-01T12:00:00Z' \
    --data-urlencode 'limit=100'
```

## Formate und Fehler

Ohne `Accept` liefert Spring JSON. Mit `Accept: application/xml` werden dieselben Felder als XML ausgegeben. Einzelne Messungen haben das Wurzelelement `measurement`. Listen haben die XML-Struktur `<List><item>…</item></List>`. Bei einem nicht unterstützten Antwortformat enthält der `406`-Fehler die Standarddarstellung JSON.

| Status | Bedeutung |
|---|---|
| `200 OK` | Anfrage erfolgreich |
| `204 No Content` | Die Station existiert und hat keine aktuelle gültige Messung |
| `400 Bad Request` | Ungültiger Filter, Zeitbereich oder Limit |
| `404 Not Found` | Unbekannte Stations-ID |
| `405 Method Not Allowed` | HTTP-Methode für den Pfad nicht verfügbar |
| `406 Not Acceptable` | Nicht unterstütztes Antwortformat |
| `500 Internal Server Error` | Unerwarteter Serverfehler mit allgemeiner Meldung |

```bash
curl -i -H 'Accept: application/xml' "$api/stations/ST-999"
curl -i "$api/stations/ST-001/measurements?limit=-1"
curl -i -H 'Accept: text/csv' "$api/stations"
```

Beispiel für eine JSON-Fehlerantwort

```json
{
  "timestamp": "2026-05-01T10:20:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Station ST-999 wurde nicht gefunden.",
  "path": "/api/v1/stations/ST-999"
}
```

Die API setzt keine Anmeldung voraus. Die Spezifikation dokumentiert das mit `security: []`. Die Endpunkte begrenzen und validieren Filtereingaben. Fehlerantworten enthalten keine Stacktraces.
