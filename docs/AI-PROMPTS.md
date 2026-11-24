# KI-Prompt-Protokoll

Für jede Etappe ergänze ich den Prompt, das Ergebnis und die Prüfung. Wörtliche Zitate stehen in Blockzitaten. Längere Eingaben werden zusätzlich mit ihrem Kontext beschrieben.

## 2026-11-24 · Projektüberblick

> lies dir mal alles durch

**Ergebnis:** Codex hat den Startercode, die Aufgabenstellung, die Build-Konfiguration und die vorhandene Abbildung des Webclients gelesen. Dabei wurde festgestellt, dass der Starter zwei Stationsendpunkte enthält und bei jedem Abruf neue Zufallswerte erzeugt.

## 2026-11-24 · Aufgabenstellung und Projektstart

Die Eingabe enthielt die vollständige Aufgabenfassung `DEZSYS_GK71_FLOODMONITOR_REST`, das Starter-Repository und am Ende folgende Arbeitsanweisung:

> lies dir die aufgabe mal durch und machs dann schritt für schritt mit mir und sag mir was ich wann wie dokumentiern muss als md wo screenshots und wann ich welche commits machen muss

Die Aufgabenfassung in der Eingabe ergänzt [TASK.md](../TASK.md) um acht Fachfragen mit Quellenpflicht und verlangt ein Prompt-Protokoll. Sie führt OpenAPI als eigenen Pflichtpunkt auf. Die fünf GET-Routen werden übernommen. Für die Statistik nennt die Aufgabe Kennzahlen, lässt den URL-Pfad aber offen.

**Ergebnis:** Codex hat den Gradle-Start mit JDK 21 in der README beschrieben und Git-Ignorierregeln für lokale Build- und IDE-Dateien ergänzt.

**Prüfung:** Gradle 8.7 hat das Projekt unter JDK 21 gebaut. Der Test-Task meldete `NO-SOURCE`. Die gestartete API lieferte fünf Stationen als JSON, Station `1` als einzelnes Objekt und `404` mit leerem Antwortkörper für Station `999`.
