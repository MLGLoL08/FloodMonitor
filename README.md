# FloodMonitor

**DEZSYS_GK71_FLOODMONITOR_REST** · Spring-Boot-Projekt für ein simuliertes Hochwasser-Frühwarnsystem. Fünf österreichische Messstationen liefern Stammdaten, vier davon produzieren laufend Messwerte. REST-API und Webclient laufen gemeinsam auf Port 8080.

## Start

Benötigt wird JDK 17 oder 21. Beim ersten Start lädt der mitgelieferte Gradle Wrapper Gradle und die Build-Abhängigkeiten herunter. [Gradle-Kompatibilität](https://docs.gradle.org/8.7/userguide/compatibility.html)

Unter macOS kannst du bei Bedarf JDK 21 für das aktuelle Terminal auswählen.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
```

```bash
./gradlew bootRun
```

Unter Windows lautet der Befehl `gradlew.bat bootRun`.

- [Webclient](http://localhost:8080/)
- [Stationsliste](http://localhost:8080/api/v1/stations)
- [OpenAPI im laufenden Server](http://localhost:8080/openapi.yaml)

Die App erzeugt beim Start die ersten Messwerte. Anschließend wird die Historie standardmäßig alle 10 Sekunden erweitert. Der Webclient lässt Datumsgrenzen in der lokalen Zeitzone eingeben und sendet UTC an die API.

## Konfiguration und Tests

Die mitgelieferte [application.properties](src/main/resources/application.properties) enthält die Standardwerte für `server.port`, `simulation.enabled` und `simulation.interval` in Millisekunden. Für eine schnellere Demo lässt sich das Intervall beim Start überschreiben.

```bash
./gradlew bootRun --args='--simulation.interval=2000'
./gradlew test
```

Die API-Tests laufen mit deaktivierter Simulation, fixer Uhr und vorbereiteten Messwerten. Sie prüfen beide Formate, Filter, Fehlerantworten, Grenzwerte und Statistik. Weitere Tests prüfen die Warnschwellen sowie das Verhalten des Simulators. Gradle schreibt den Testreport nach `build/reports/tests/test/index.html`.

## Dokumentation

- [Aufgabenbasis](TASK.md)
- [Architektur und Datenmodell](docs/ARCHITEKTUR.md)
- [Simulations- und Warnregeln](docs/SIMULATION.md)
- [API-Anleitung mit JSON- und XML-Beispielen](docs/API.md)
- [OpenAPI-Spezifikation](src/main/resources/static/openapi.yaml)
- [Cheatsheet mit Quellen](docs/CHEATSHEET.md)
- [KI-Prompt-Protokoll](docs/AI-PROMPTS.md)

## Webclient

**JSON · Wien mit aktuellem Pegel und Messhistorie**

![FloodMonitor in JSON mit Messwerten für Wien](docs/screenshots/webclient-json.png)

**XML · Linz mit Datumsgrenze, Warnstufe und Limit**

![FloodMonitor in XML mit Zeitraum- und Warnstufenfilter für Linz](docs/screenshots/webclient-xml-filter.png)

## Kurze Reflexion

Der Starter legte bei jedem Aufruf neue Zufallswerte an. Für vergleichbare Messverläufe mussten Stationsstammdaten und Messungen getrennt werden. Der Scheduler baut auf dem jeweils letzten Wasserstand auf. Dadurch kann die API dieselbe Messhistorie wiederholt abfragen und filtern.

XML-Listen brauchen ein gemeinsames Dokumentelement. Der Browser liest die `item`-Elemente aus und verwendet anschließend denselben Darstellungsweg wie für JSON. Bei der Browserprüfung fiel auf, dass ein über `q=0` ausgeschlossenes Format zunächst trotzdem geliefert wurde. Die Formatwahl berücksichtigt jetzt die Qualität und Spezifität der Medienbereiche. Ein zusätzlicher Test deckt den Fall ab.
