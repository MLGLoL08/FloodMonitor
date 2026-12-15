# gRPC-API · floodmonitor.v1

Der Dienst `floodmonitor.v1.FloodMonitorService` lauscht lokal auf `127.0.0.1:9090`. Alle sechs Methoden stehen im [Vertrag](../src/main/proto/flood_monitor.proto). Die Beispiele setzen den laufenden Server und die aktivierte Python-Umgebung aus der [Startanleitung](../README.md) voraus.

## Methoden

Im Vertrag heißt die Eingabe jeweils wie die Methode mit dem Suffix `Request`. Listen stehen in einem gleichnamigen `Response`-Typ. Die ersten fünf Aufrufe liefern je eine Antwort.

| Methode | Pflichtfeld | Optionale Filter | Ergebnis |
|---|---|---|---|
| `ListStations` | – | `river`, `is_active`, `warning_level` | `stations` mit Stammdaten in Repository-Reihenfolge und `generated_at` für die Erstellungszeit der Antwort |
| `GetStation` | `station_id` | – | Eine `Station` mit Koordinaten und Schwellen |
| `GetLatestMeasurement` | `station_id` | – | Letzte gespeicherte `Measurement`, auch wenn sie bereits veraltet ist |
| `ListMeasurements` | `station_id` | `from`, `to`, `limit`, `warning_level` | `measurements` absteigend nach Messzeit, nach dem Filtern begrenzt |
| `ListAlerts` | – | `river`, `warning_level` | `alerts` mit vollständigen aktuellen Messungen, neueste zuerst, bei Gleichstand nach Stations-ID |
| `SubscribeMeasurements` | `station_id` | `warning_level` | Serverstream mit je einer `Measurement` pro passendem neuen Wert |

- **Stationen** heißen `ST-001` bis `ST-005`. Die Zahlen `1` bis `5` funktionieren als Aliase. Der Server entfernt äußere Leerzeichen. Flussnamen vergleicht er ohne Beachtung der Großschreibung. Ein unbekannter Fluss führt zu einer leeren Liste.
- **Präsenz** bestimmt, ob ein Filter angewendet wird. Ohne `is_active` werden aktive und inaktive Stationen berücksichtigt. Bei `false` bleibt Innsbruck übrig. Ohne `limit` gelten 100, erlaubt sind 1 bis 1000 einschließlich.
- **Zeiten** sind Protobuf-Timestamps. Die CLI akzeptiert RFC-3339-Zeitpunkte mit Zeitzone. Beide Grenzen sind inklusiv und einzeln verwendbar. Gleiche Grenzen wählen einen exakten Zeitpunkt. Die Ausgabe verwendet UTC.
- **Warnstufen** in der CLI sind `NORMAL`, `WARNING`, `CRITICAL` und `UNKNOWN`. Im Vertrag steht davor `WARNING_LEVEL_`. Stationen werden nach der aktuell wirksamen Warnstufe gefiltert, Historie und Stream nach der Einstufung beim Speichern.
- **Alerts** setzen eine aktive Station mit gültigem, maximal drei Intervalle altem letzten Messwert und Warnstufe `WARNING` oder `CRITICAL` voraus. Auch eine frühere kritische Messung entfällt, sobald ein neuer normaler Wert vorliegt. Die Filter `NORMAL` und `UNKNOWN` ergeben bei Alerts eine leere Liste.

## Aufrufe mit Filtern

```bash
python client/flood.py stations --river Donau --active true --warning NORMAL
python client/flood.py history ST-001 --from 2026-01-01T00:00:00Z --to 2027-01-01T00:00:00Z --limit 10 --warning NORMAL
python client/flood.py alerts --river Donau --warning CRITICAL
python client/flood.py live ST-001 --warning NORMAL --deadline 60 --count 3
```

Der letzte Aufruf beendet das Abo nach drei passenden Werten. Sind nach 60 Sekunden weniger als drei eingetroffen, endet der Aufruf mit `DEADLINE_EXCEEDED`. Ein Abo auf eine inaktive Station kann bis zum Abbruch offen bleiben.

## Vertrag inspizieren

Die generierten Python-Deskriptoren lassen sich auch bei gestopptem Server auslesen. Dieses Beispiel zeigt die Nachrichtentypen, die Streaming-Richtung und den Unterschied zwischen ausgelassenem und explizitem `false`.

```bash
python - <<'PY'
import sys
sys.path.insert(0, "build/generated/python")
import flood_monitor_pb2 as pb

service = pb.DESCRIPTOR.services_by_name["FloodMonitorService"]
for method in service.methods:
    print(method.name, method.input_type.name, method.output_type.name, method.server_streaming)

for request in (pb.ListStationsRequest(), pb.ListStationsRequest(is_active=False)):
    print(request.HasField("is_active"), request.is_active)
PY
```

Nur bei `SubscribeMeasurements` ist `server_streaming` wahr. Die letzten Zeilen ergeben `False False` und `True False`.

Für die Inspektion über [grpcurl](https://github.com/fullstorydev/grpcurl) dient die lokale Proto-Datei als Schema. Damit kann man direkt mit dem Java-Server sprechen.

```bash
grpcurl -import-path src/main/proto -proto flood_monitor.proto describe floodmonitor.v1.FloodMonitorService
grpcurl -plaintext -import-path src/main/proto -proto flood_monitor.proto -d '{"isActive":false}' 127.0.0.1:9090 floodmonitor.v1.FloodMonitorService/ListStations
grpcurl -plaintext -import-path src/main/proto -proto flood_monitor.proto -d '{"stationId":"ST-001"}' 127.0.0.1:9090 floodmonitor.v1.FloodMonitorService/SubscribeMeasurements
```

## Status und Lebensdauer

| Status | Auslöser |
|---|---|
| `OK` | Erfolgreiche Antwort, auch bei einer leeren Ergebnisliste |
| `INVALID_ARGUMENT` | Leere Pflicht-ID, leerer gesetzter Fluss, ungültiger Zeitstempel, umgekehrter Zeitraum, ungültiges Limit, explizites `UNSPECIFIED` oder unbekannte Enum-Zahl |
| `NOT_FOUND` | Unbekannte Stations-ID oder fehlende Messung bei `GetLatestMeasurement` |
| `DEADLINE_EXCEEDED` | Die Zeitgrenze des Clients ist erreicht |
| `CANCELLED` | Client bricht einen laufenden RPC ab |
| `RESOURCE_EXHAUSTED` | Der Puffer eines Abos läuft voll |
| `UNAVAILABLE` | Server unerreichbar oder der Executor nimmt keine Arbeit mehr an |
| `INTERNAL` | Unerwarteter Serverfehler, Details nur im Serverlog |

`GrpcErrors` übersetzt fachliche Ausnahmen und Laufzeitfehler. Fristablauf und Abbruch behandelt auch die gRPC-Laufzeit. Der Python-Client setzt für jede Einzelabfrage standardmäßig fünf Sekunden an. Mehrere IDs bei `latest` oder `station` teilen sich einen blockierenden Stub und einen Channel. Für `live` bindet die CLI dieselbe generierte Stub-Klasse an einen asynchronen `grpc.aio`-Channel. Die Kontextmanager schließen den jeweiligen Channel. Bei Strg+C oder Erreichen von `--count` ruft die CLI im `finally`-Block `cancel()` auf.

Der Server registriert einen Listener nach Validierung der Anfrage. Registrierung und Speicherung sind im Repository synchronisiert. Die Historie wird beim Abonnieren nie gelesen. Jedes Abo puffert höchstens 32 passende Werte in Reihenfolge. Ein Worker sendet nur bei `isReady()`. Bei fehlender Bereitschaft wartet das Abo auf `onReady`. Der 33. noch ausstehende Wert löst bei vollem Puffer `RESOURCE_EXHAUSTED` aus. Der Client kann die Lücke über die Historie nachlesen und sich neu anmelden.

Pro Abo läuft höchstens ein Sender. Beim Abbruch entfernt der Cancel-Handler den Listener und leert die Queue. Bei einem Serverfehler schließt der Sender das Abo und meldet einmal `onError`. Ein bereits geschlossener Stream verarbeitet keine neuen Werte. Ein reguläres Ende der Einzelabfragen signalisiert `onCompleted`. [gRPC Flow Control](https://grpc.io/docs/guides/flow-control/) · [Cancellation](https://grpc.io/docs/guides/cancellation/)

## Konsolenprotokoll vom 15.12.2026

Ausgaben aus dem Testlauf mit einer Sekunde Simulationsintervall, nach Befehl gruppiert. Die Messwerte ändern sich bei jedem Lauf. Die letzte Abfrage lief nach dem manuellen Abbruch eines weiteren Live-Abos.

```text
$ python client/flood.py stations --active false
ST-005  Station Innsbruck  Inn  inaktiv  (47.2692, 11.4041)  Normal/Warnung/Kritisch 180/280/390 cm

$ python client/flood.py stations --river Donau
ST-001  Station Wien  Donau  aktiv  (48.2082, 16.3738)  Normal/Warnung/Kritisch 200/300/400 cm
ST-002  Station Linz  Donau  aktiv  (48.3069, 14.2858)  Normal/Warnung/Kritisch 150/265/375 cm

$ python client/flood.py station ST-001
ST-001  Station Wien  Donau  aktiv  (48.2082, 16.3738)  Normal/Warnung/Kritisch 200/300/400 cm

$ python client/flood.py latest ST-001 ST-002
ST-001  2026-12-15T08:14:45.189611Z  199.6 cm  438.8 m³/s  3.4 mm/h  11 °C  Akku 93%  ONLINE  NORMAL
ST-002  2026-12-15T08:14:45.189611Z  203.5 cm  505.8 m³/s  0 mm/h  9.6 °C  Akku 63%  ONLINE  NORMAL

$ python client/flood.py history ST-001 --from 2026-01-01T00:00:00Z --limit 2
ST-001  2026-12-15T08:14:45.189611Z  199.6 cm  438.8 m³/s  3.4 mm/h  11 °C  Akku 93%  ONLINE  NORMAL
ST-001  2026-12-15T08:14:44.186666Z  198.7 cm  436 m³/s  2.9 mm/h  10.9 °C  Akku 93%  ONLINE  NORMAL

$ python client/flood.py alerts
Keine Treffer.

$ python client/flood.py station ST-999
NOT_FOUND – Station ST-999 wurde nicht gefunden.

$ python client/flood.py history ST-001 --limit 0
INVALID_ARGUMENT – limit muss eine ganze Zahl zwischen 1 und 1000 sein.

$ python client/flood.py live ST-001 --count 3
ST-001  2026-12-15T08:14:47.195725Z  200 cm  440 m³/s  3.1 mm/h  11.2 °C  Akku 90%  ONLINE  NORMAL
ST-001  2026-12-15T08:14:48.201178Z  202.1 cm  446.5 m³/s  3.3 mm/h  11.4 °C  Akku 90%  ONLINE  NORMAL
ST-001  2026-12-15T08:14:49.204664Z  203.6 cm  451.1 m³/s  3 mm/h  11.5 °C  Akku 90%  ONLINE  NORMAL

$ python client/flood.py live ST-005 --deadline 1
DEADLINE_EXCEEDED – Zeitlimit für den Aufruf überschritten.

$ python client/flood.py alerts --river Donau
Keine Treffer.
```
