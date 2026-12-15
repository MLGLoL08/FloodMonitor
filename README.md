# FloodMonitor · gRPC und REST

**DEZSYS_GK72_FLOODMONITOR_GRPC** erweitert das Hochwasser-Monitoring aus GK71. Ein Java-Server simuliert vier aktive Messstationen und verwaltet eine fünfte, inaktive Station. Die Python-CLI ruft über gRPC Stammdaten, Messwerte und Warnungen ab und kann neue Messwerte abonnieren. Der Webclient greift über REST auf dieselben Daten zu.

[GitHub-Branch für die Abgabe](https://github.com/MLGLoL08/FloodMonitor/tree/gRPC) · [gRPC-Vertrag](src/main/proto/flood_monitor.proto) · [Umsetzungsprotokoll](docs/PROTOKOLL-GRPC.md) · [Cheatsheet mit 13 Antworten](docs/CHEATSHEET-GRPC.md)

## Bauen und testen

Voraussetzungen sind ein JDK 17 oder 21 und Python 3.9 oder neuer mit `venv` und `pip`. Getestet mit JDK 21 und Python 3.9.6 auf macOS. Der erste Build braucht Zugriff auf die Gradle- und Python-Paketquellen. Alle Befehle laufen im Projektverzeichnis.

```bash
# Unter macOS bei mehreren installierten JDKs
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew clean build
```

Der Gradle Wrapper lädt Gradle 8.7. Das Protobuf-Plugin erzeugt Java-Klassen und Stubs unter `build/generated/source/proto/main/`. Gradle legt außerdem `.venv` an, installiert die [Python-Abhängigkeiten](client/requirements.txt) und erzeugt `flood_monitor_pb2.py` und `flood_monitor_pb2_grpc.py` unter `build/generated/python/`. Für die erste Einrichtung lässt sich der Interpreter mit `-Ppython=/pfad/zu/python3` auswählen.

## Terminal 1 · Server

```bash
./gradlew bootRun
```

Spring Boot startet gRPC auf `127.0.0.1:9090` und REST mit dem [Webclient](http://localhost:8080/) auf Port 8080. Die erste Messung entsteht beim Start. Standardmäßig folgen weitere alle zehn Sekunden. Für eine schnelle Vorführung kann der Server so gestartet werden.

```bash
./gradlew bootRun --args='--grpc.address=127.0.0.1 --grpc.port=9090 --simulation.interval=1000'
```

Die [Konfiguration](src/main/resources/application.properties) enthält auch `server.port` für REST und `simulation.enabled` zum Abschalten der Simulation. Das Intervall wird in Millisekunden angegeben. Die lokale Demo verwendet unverschlüsseltes gRPC ohne Anmeldung.

## Terminal 2 · Python-Client

```bash
source .venv/bin/activate
python client/flood.py stations
python client/flood.py stations --active false
python client/flood.py station ST-001
python client/flood.py latest ST-001 ST-002
python client/flood.py history ST-001 --limit 3
python client/flood.py alerts --river Donau
python client/flood.py live ST-001 --count 3
```

Mit `python client/flood.py live ST-001` läuft das Abo bis zum Abbruch mit **Strg+C**. Der Server läuft im ersten Terminal weiter. Für ein anderes Ziel oder Timeout stehen globale Optionen vor dem Befehl, etwa `python client/flood.py --target 127.0.0.1:9090 --timeout 3 stations`. Nach einer Vertragsänderung erzeugt `./gradlew generatePython` die Python-Dateien separat.

Unter Windows lauten die Befehle für den Wrapper `gradlew.bat` und für die Aktivierung in PowerShell `.\.venv\Scripts\Activate.ps1`.

## Tests und Dokumentation

`./gradlew test` startet die Java-Tests. Der [gRPC-Integrationstest](src/test/java/com/example/floodmonitor/grpc/FloodGrpcTest.java) verwendet einen In-Process-Server, generierte Stubs, eine feste Uhr und kontrollierte Messungen. Der Bericht liegt unter `build/reports/tests/test/index.html`.

- [Alle RPCs, Filter, Statuscodes, Inspektion und Konsolenausgaben](docs/GRPC.md)
- [Architektur, Datenmodell, Mapping und Vergleich mit REST](docs/ARCHITEKTUR.md)
- [Simulation, Warnschwellen und Aktualität](docs/SIMULATION.md)
- [Arbeitsschritte, Probleme und Reflexion](docs/PROTOKOLL-GRPC.md)
- [KI-Prompts](docs/AI-PROMPTS.md)
- [REST-Aufgabe GK71](TASK.md) · [REST-API mit JSON und XML](docs/API.md) · [OpenAPI](src/main/resources/static/openapi.yaml) · [REST-Cheatsheet](docs/CHEATSHEET.md)

## Webclient aus GK71

**JSON · Wien mit aktuellem Pegel und Messhistorie**

![FloodMonitor in JSON mit Messwerten für Wien](docs/screenshots/webclient-json.png)

**XML · Linz mit Datumsgrenze, Warnstufe und Limit**

![FloodMonitor in XML mit Zeitraum- und Warnstufenfilter für Linz](docs/screenshots/webclient-xml-filter.png)

## Rückblick auf GK71

Der Starter legte bei jedem Aufruf neue Zufallswerte an. Für vergleichbare Messverläufe mussten Stationsstammdaten und Messungen getrennt werden. Der Scheduler baut auf dem jeweils letzten Wasserstand auf. Dadurch kann die API dieselbe Messhistorie wiederholt abfragen und filtern.

XML-Listen brauchen ein gemeinsames Dokumentelement. Der Browser liest die `item`-Elemente aus und verwendet anschließend denselben Darstellungsweg wie für JSON. Bei der Browserprüfung fiel auf, dass ein über `q=0` ausgeschlossenes Format zunächst trotzdem geliefert wurde. Die Formatwahl berücksichtigt jetzt die Qualität und Spezifität der Medienbereiche. Ein zusätzlicher Test deckt den Fall ab.
