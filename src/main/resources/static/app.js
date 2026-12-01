/* global $ */
$(function () {
    const number = new Intl.NumberFormat("de-AT", {maximumFractionDigits: 1});
    const dateTime = new Intl.DateTimeFormat("de-AT", {dateStyle: "short", timeStyle: "medium"});
    const time = new Intl.DateTimeFormat("de-AT", {timeStyle: "medium"});
    const warningLevels = ["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"];
    const metrics = [
        ["Wasserstand", "waterLevel", "cm"], ["Durchfluss", "flowRate", "m³/s"],
        ["Niederschlag", "rainfall", "mm/h"], ["Lufttemperatur", "temperature", "°C"],
        ["Akku", "batteryLevel", "%"]
    ];
    let activeFilters = {};
    let requestId = 0;
    let loading = false;

    function xmlObject(element) {
        return Object.fromEntries(Array.from(element.children, child => [
            child.localName, child.childElementCount ? xmlObject(child) : child.textContent
        ]));
    }

    async function fetchApi(path, format, query = {}, collection = false) {
        const accept = format === "xml" ? "application/xml" : "application/json";
        const response = await $.ajax({
            url: "api/v1/" + path,
            data: query,
            dataType: format,
            headers: {Accept: accept},
            timeout: 8000
        });
        if (response == null || format === "json") {
            return response;
        }
        return collection
            ? Array.from(response.documentElement.children, xmlObject)
            : xmlObject(response.documentElement);
    }

    function textError(response) {
        const message = response?.responseJSON?.message
            || response?.responseXML?.querySelector("message")?.textContent;
        if (message) {
            return message;
        }
        return response?.status
            ? "Die Messdaten konnten nicht geladen werden (HTTP " + response.status + ")."
            : "Die Verbindung zum FloodMonitor-Server ist fehlgeschlagen.";
    }

    function readFilters() {
        const filters = {limit: $("#limit").val()};
        for (const key of ["from", "to"]) {
            const value = $("#" + key).val();
            if (value) {
                filters[key] = new Date(value).toISOString();
            }
        }
        if ($("#warning").val()) {
            filters.warningLevel = $("#warning").val();
        }
        return filters;
    }

    function numeric(value, unit = "") {
        if (value == null || value === "") {
            return "—";
        }
        return number.format(Number(value)) + (unit ? " " + unit : "");
    }

    function badge(level) {
        const label = warningLevels.includes(level) ? level : "UNKNOWN";
        return $("<span>").addClass("badge").attr("data-level", label).text(label);
    }

    function metric(label, value) {
        return $("<dl>").addClass("metric").append($("<dt>").text(label), $("<dd>").text(value));
    }

    function renderStationSelect(stations, selected) {
        $("#station").empty().append(stations.map(station => $("<option>")
            .val(station.id).text(station.name + " · " + station.river
                + (String(station.isActive) === "true" ? "" : " (inaktiv)")))).val(selected);
        const activeCount = stations.filter(station => String(station.isActive) === "true").length;
        $("#network-status").text(activeCount + " von " + stations.length + " Stationen aktiv");
    }

    function renderLatest(station, latest) {
        $("#station-meta").text(station.name + " · " + station.river + " · " + station.id);
        const level = latest?.warningLevel ?? "UNKNOWN";
        $("#current-warning").attr("data-level", level).text(level);
        const target = $("#latest").empty();
        if (!latest) {
            target.append($("<p>").addClass("empty").text("Keine aktuelle Messung vorhanden."));
            return;
        }
        target.append(metrics.map(([label, key, unit]) => metric(label, numeric(latest[key], unit))));
        target.append(metric("Stationsstatus", latest.status),
            metric("Gemessen um", time.format(new Date(latest.timestamp))));
    }

    function renderHistory(station, history) {
        $("#history-info").text(history.length + " Messwerte · Neueste zuerst");
        const target = $("#history").empty();
        if (!history.length) {
            target.append($("<tr>").append($("<td>").attr("colspan", 8).addClass("empty")
                .text("Für die gewählten Filter liegen keine Messwerte vor.")));
            return;
        }
        for (const measurement of history) {
            const fields = [station.name, dateTime.format(new Date(measurement.timestamp)),
                numeric(measurement.waterLevel, "cm"), numeric(measurement.flowRate, "m³/s"),
                numeric(measurement.rainfall, "mm/h"), numeric(measurement.batteryLevel, "%"),
                measurement.status];
            target.append($("<tr>").append(fields.map(value => $("<td>").text(value)),
                $("<td>").append(badge(measurement.warningLevel))));
        }
    }

    function renderAlerts(alerts) {
        const target = $("#alerts").empty();
        if (!alerts.length) {
            target.append($("<li>").addClass("empty").text("Derzeit sind keine Warnungen aktiv."));
            return;
        }
        for (const alert of alerts) {
            target.append($("<li>").append(badge(alert.warningLevel),
                document.createTextNode(alert.stationName + " · " + numeric(alert.waterLevel, "cm"))));
        }
    }

    function renderStatistics(stats) {
        const fields = [
            ["Niedrigster Pegel", "minWaterLevel", "cm"], ["Höchster Pegel", "maxWaterLevel", "cm"],
            ["Mittlerer Pegel", "averageWaterLevel", "cm"], ["Mittlerer Durchfluss", "averageFlowRate", "m³/s"],
            ["Summe Niederschlagsraten", "rainfallSum", "mm/h"], ["Messungen", "measurementCount"],
            ["Warnungen", "warningCount"], ["Kritische Warnungen", "criticalWarningCount"]
        ];
        $("#statistics").empty().append(fields.map(([label, key, unit]) => metric(label, numeric(stats[key], unit))));
    }

    async function refresh(showLoading) {
        const id = ++requestId;
        const format = $("#format").val();
        const selected = $("#station").val();
        loading = true;
        $("#error").prop("hidden", true);
        if (showLoading) {
            $("#status").text("Messdaten werden geladen …");
        }
        try {
            const stations = await fetchApi("stations", format, {}, true);
            if (id !== requestId) {
                return;
            }
            const station = stations.find(item => item.id === selected) ?? stations[0];
            if (!station) {
                $("#status").text("Es sind keine Messstationen verfügbar.");
                return;
            }
            renderStationSelect(stations, station.id);
            const path = "stations/" + encodeURIComponent(station.id);
            const period = Object.fromEntries(Object.entries(activeFilters)
                .filter(([key]) => key === "from" || key === "to"));
            const [latest, history, alerts, stats] = await Promise.all([
                fetchApi(path + "/measurements/latest", format),
                fetchApi(path + "/measurements", format, activeFilters, true),
                fetchApi("alerts", format, {}, true),
                fetchApi(path + "/statistics", format, period)
            ]);
            if (id !== requestId) {
                return;
            }
            renderLatest(station, latest);
            renderHistory(station, history);
            renderAlerts(alerts);
            renderStatistics(stats);
            $("#status").text("Aktualisiert um " + time.format(new Date()) + " · " + format.toUpperCase());
        } catch (error) {
            if (id === requestId) {
                $("#status").text("Aktualisierung fehlgeschlagen. Falls vorhanden, bleiben die letzten Daten sichtbar.");
                $("#error").text(textError(error)).prop("hidden", false);
            }
        } finally {
            if (id === requestId) {
                loading = false;
            }
        }
    }

    $("#filters").on("submit", function (event) {
        event.preventDefault();
        activeFilters = readFilters();
        refresh(true);
    });
    $("#station, #format").on("change", () => refresh(true));
    setInterval(() => {
        if (!loading && $("#auto-refresh").is(":checked")) {
            refresh(false);
        }
    }, 10000);
    activeFilters = readFilters();
    refresh(true);
});
