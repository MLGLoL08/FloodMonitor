# KI-Prompt-Protokoll

Für jede Etappe ergänze ich den Prompt, das Ergebnis und die Prüfung. Wörtliche Zitate stehen in Blockzitaten. Längere Eingaben werden zusätzlich mit ihrem Kontext beschrieben.

## 2026-11-24 · Projektüberblick

> lies dir mal alles durch

Codex hat den Startercode, die Aufgabenstellung, die Build-Konfiguration und die vorhandene Abbildung des Webclients gelesen. Der Starter enthielt zwei Stationsendpunkte und erzeugte bei jedem Abruf neue Zufallswerte.

## 2026-11-24 · Aufgabenstellung und Projektstart

Die Eingabe enthielt die vollständige Aufgabenfassung `DEZSYS_GK71_FLOODMONITOR_REST`, das Starter-Repository und am Ende folgende Arbeitsanweisung:

> lies dir die aufgabe mal durch und machs dann schritt für schritt mit mir und sag mir was ich wann wie dokumentiern muss als md wo screenshots und wann ich welche commits machen muss

Die Aufgabenfassung in der Eingabe ergänzt [TASK.md](../TASK.md) um acht Fachfragen mit Quellenpflicht und verlangt ein Prompt-Protokoll. Sie führt OpenAPI als eigenen Pflichtpunkt auf. Die fünf GET-Routen werden übernommen. Für die Statistik nennt die Aufgabe Kennzahlen, lässt den URL-Pfad aber offen.

Codex hat den Gradle-Start mit JDK 21 in der README beschrieben und Git-Ignorierregeln für lokale Build- und IDE-Dateien ergänzt.

Gradle 8.7 hat das Projekt unter JDK 21 gebaut. Der Test-Task meldete `NO-SOURCE`. Die gestartete API lieferte fünf Stationen als JSON, Station `1` als einzelnes Objekt und `404` mit leerem Antwortkörper für Station `999`.

## 2026-11-24 · Datenmodell und Stationsliste

> was muss ich jetzt machen wo muss ich weiter machen

> ich habe die 3 datein angelegt und bescrieben

> was ist die aufgabe für Stadion ich möchte es selber schreiben ich muss nur wissen was gefragt ist dafür

> Station ist gemacht

> ich habe die Station bearbeitet udn begonnen mit simulationService

> Also so wie es jetzt ist?

> gemacht

> jetzt ist es fertig

Codex hat die Pflichtfelder erklärt und die vom Nutzer geschriebenen Records und Enums geprüft. Der Nutzer hat das Datenmodell und die feste Stationsliste implementiert. Das Projekt ließ sich bauen und beide vorhandenen Stationsrouten lieferten die Stammdaten. Der Zwischenstand wurde als `1fbe901` (`Models created`) gespeichert.

## 2026-12-01 · Fertigstellung

> kennst du noch das aufgabenziel?

> mach mir die Aufgabe fertig

> machst du zwischendurch auch commits?

Codex hat die deutsche Aufgabenfassung aus dem Chat umgesetzt. Dazu gehören die periodische Simulation, die REST-API mit Datenformaten und Filtern, die Statistik, der Webclient, automatisierte Tests, OpenAPI und die Abgabedokumentation. Die Umsetzungsabschnitte wurden in lokalen Git-Commits festgehalten.

Der Gradle-Build und alle 25 automatisierten Tests liefen unter JDK 21 durch. In Firefox wurden JSON und XML, Stationswechsel, Zeitraum, Warnstufe, Limit, Auto-Refresh, Fehlermeldung und eine inaktive Station überprüft. Die Screenshots in der README wurden bei dieser Prüfung aus der laufenden App aufgenommen.

## 2026-12-15 · GK72 auf dem Branch gRPC

Als Kontext wurde der englische Aufgabentext `DEZSYS_GK72_FLOODMONITOR_GRPC` mit Anforderungen, Bewertung und Abnahmekriterien eingefügt. Die folgenden Arbeitsaufträge stammen aus demselben Chat.

> lies dir die aufgabe durch was ich machen muss

> lies dir jetzt mein projekt durch ich bin in einem neuen branch grpc und will da die aufgabe machen

> jetzt setz mir die ganze aufgabe bitte um auch mit den docs

> mach auch git commits dazwischen

Codex hat den vorhandenen GK71-Code analysiert, den Protobuf-Vertrag und die Gradle-Aufgaben erstellt, die Services angepasst, den gRPC-Server und den Python-Client implementiert und die Tests sowie die GK72-Dokumentation verfasst. Die Arbeit wurde in einzelne Git-Commits aufgeteilt. Die Prüfungen umfassen einen frischen lokalen Klon und Aufrufe gegen den laufenden Java-Server. Die einzelnen Schritte und Ergebnisse stehen im [Protokoll](PROTOKOLL-GRPC.md).
