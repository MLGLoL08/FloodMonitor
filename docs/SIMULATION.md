# Messwertsimulation

Die erste Messung pro aktiver Station entsteht beim Start. Weitere Messungen folgen standardmäßig alle 10.000 ms. `simulation.interval` legt die Pause nach jedem Durchlauf fest. `simulation.enabled=false` schaltet die Simulation ab. Die API-Tests setzen die Option und befüllen das Repository mit festen Zeitpunkten und Messwerten.

| Messgröße | Regel |
|---|---|
| Wasserstand | Startet am Normalpegel. Je Durchlauf nähert sich der Pegel um 2,5 % der Differenz dem Normalpegel an. Die Niederschlagsrate beeinflusst die Änderung mit `0,5 × (rainfall − 2)` cm. Dazu kommt eine Schwankung von bis zu ±1,5 cm. Der Pegel bleibt mindestens 0 cm. |
| Niederschlag | 92 % des vorherigen Werts bleiben erhalten. Dazu kommen eine Schwankung von bis zu ±0,9 mm/h und mit 4 % Wahrscheinlichkeit ein Schauer, der 4 bis 17 mm/h beiträgt. Der Wert bleibt zwischen 0 und 60 mm/h. |
| Durchfluss | Je Station steigt der Durchfluss mit dem Wasserstand. Die Formel lautet `2.2 × Normalpegel × (Wasserstand / Normalpegel)^1.4` m³/s, wobei beide Pegel in cm eingesetzt werden. |
| Lufttemperatur | Startet zwischen 9 und 17 °C und schwankt in kleinen Schritten. Der Bereich ist auf −15 bis 35 °C begrenzt. |
| Akku und Status | Startet zwischen 65 und 100 %. Je regulärem Durchlauf kann der Akku mit 12 % Wahrscheinlichkeit bis zu drei Prozentpunkte verlieren. Bei höchstens 15 % wechselt die Station zu `MAINTENANCE` und lädt mit fünf Prozentpunkten pro Durchlauf bis mindestens 30 %. Im regulären Betrieb kann mit 0,1 % Wahrscheinlichkeit ein Ausfall auftreten. Der letzte Messwert enthält dann 0 % und `OFFLINE`. Danach erzeugt die Station keine weiteren Messungen. |

Bei deaktivierten Stationen entfallen alle Messungen. Pegel, Durchfluss, Niederschlag und Temperatur werden auf eine Nachkommastelle gerundet. Die Regeln simulieren plausible Verläufe für die Übung.

## Warnstufen

| Bedingung | Warnstufe |
|---|---|
| Pegel mindestens auf der kritischen Schwelle | `CRITICAL` |
| Pegel mindestens auf der Warnschwelle und unter der kritischen Schwelle | `WARNING` |
| Gültiger Pegel unter der Warnschwelle | `NORMAL` |
| Ungültiger Pegel oder keine aktuelle gültige Messung | `UNKNOWN` |

Eine Messung gilt als aktuell, wenn sie höchstens drei Simulationsintervalle alt ist und von einer aktiven Station mit gültigem Messwert stammt. Der Server prüft zuerst die kritische Schwelle. Historische Messungen behalten die beim Speichern berechnete Warnstufe.
