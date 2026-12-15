package com.example.floodmonitor.service;

import com.example.floodmonitor.error.ApiException;
import com.example.floodmonitor.model.Alert;
import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.MeasurementStatistics;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.StationStatus;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.repository.MeasurementRepository;
import com.example.floodmonitor.repository.StationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

@Service
public class StationService {
    private final StationRepository stations;
    private final MeasurementRepository measurements;
    private final Clock clock;
    private final Duration freshness;

    public StationService(StationRepository stations, MeasurementRepository measurements, Clock clock,
                          @Value("${simulation.interval}") long simulationInterval) {
        if (simulationInterval <= 0) {
            throw new IllegalArgumentException("simulation.interval muss positiv sein.");
        }
        this.stations = stations;
        this.measurements = measurements;
        this.clock = clock;
        this.freshness = Duration.ofMillis(simulationInterval).multipliedBy(3);
    }

    public List<Station> findStations(String river, Boolean active, WarningLevel level) {
        Instant cutoff = clock.instant().minus(freshness);
        return stations.findAll().stream()
                .filter(station -> matchesRiver(station, river))
                .filter(station -> active == null || station.isActive() == active)
                .filter(station -> level == null || currentMeasurement(station, cutoff)
                        .map(Measurement::warningLevel).orElse(WarningLevel.UNKNOWN) == level)
                .toList();
    }

    public Station findStation(String id) {
        return stations.findById(id).orElseThrow(() ->
                new ApiException(ApiException.Kind.NOT_FOUND, "Station " + id + " wurde nicht gefunden."));
    }

    public Measurement latestStored(String id) {
        return measurements.findLatest(findStation(id).id()).orElseThrow(() ->
                new ApiException(ApiException.Kind.NOT_FOUND, "Keine Messung für Station " + id + " vorhanden."));
    }

    public Runnable subscribe(String id, WarningLevel level, Consumer<Measurement> listener) {
        String stationId = findStation(id).id();
        return measurements.onSave(measurement -> {
            if (stationId.equals(measurement.stationId()) && (level == null || level == measurement.warningLevel())) {
                listener.accept(measurement);
            }
        });
    }

    public Optional<Measurement> findLatest(String id) {
        return currentMeasurement(findStation(id), clock.instant().minus(freshness));
    }

    public List<Measurement> findHistory(String id, MeasurementFilter filter) {
        return measurements.findAll(findStation(id).id()).stream()
                .filter(filter::matches)
                .limit(filter.limit())
                .toList();
    }

    public List<Alert> findAlerts(String river, WarningLevel level) {
        return alertMeasurements(river, level).stream().map(measurement -> {
            Station station = findStation(measurement.stationId());
            return new Alert(station.id(), station.name(), station.river(),
                    measurement.timestamp(), measurement.waterLevel(), measurement.warningLevel());
        }).toList();
    }

    public List<Measurement> alertMeasurements(String river, WarningLevel level) {
        Instant cutoff = clock.instant().minus(freshness);
        return stations.findAll().stream()
                .filter(station -> matchesRiver(station, river))
                .flatMap(station -> currentMeasurement(station, cutoff)
                        .filter(measurement -> isAlert(measurement.warningLevel()))
                        .filter(measurement -> level == null || level == measurement.warningLevel())
                        .stream())
                .sorted(Comparator.comparing(Measurement::timestamp).reversed().thenComparing(Measurement::stationId))
                .toList();
    }

    public MeasurementStatistics calculateStatistics(String id, MeasurementFilter filter) {
        Station station = findStation(id);
        List<Measurement> history = measurements.findAll(station.id()).stream().filter(filter::matches).toList();
        DoubleSummaryStatistics waterLevels = new DoubleSummaryStatistics();
        double flowSum = 0;
        double rainfallSum = 0;
        int warningCount = 0;
        int criticalCount = 0;
        for (Measurement measurement : history) {
            waterLevels.accept(measurement.waterLevel());
            flowSum += measurement.flowRate();
            rainfallSum += measurement.rainfall();
            if (measurement.warningLevel() == WarningLevel.WARNING) {
                warningCount++;
            } else if (measurement.warningLevel() == WarningLevel.CRITICAL) {
                criticalCount++;
            }
        }
        int count = history.size();
        return new MeasurementStatistics(station.id(),
                count == 0 ? null : waterLevels.getMin(),
                count == 0 ? null : waterLevels.getMax(),
                count == 0 ? null : waterLevels.getAverage(),
                count == 0 ? null : flowSum / count,
                rainfallSum, count, warningCount, criticalCount);
    }

    private Optional<Measurement> currentMeasurement(Station station, Instant cutoff) {
        if (!station.isActive()) {
            return Optional.empty();
        }
        return measurements.findLatest(station.id())
                .filter(measurement -> !measurement.timestamp().isBefore(cutoff))
                .filter(measurement -> measurement.status() != StationStatus.OFFLINE
                        && measurement.warningLevel() != WarningLevel.UNKNOWN);
    }

    private boolean matchesRiver(Station station, String river) {
        return river == null || station.river().equalsIgnoreCase(river.strip());
    }

    private boolean isAlert(WarningLevel level) {
        return level == WarningLevel.WARNING || level == WarningLevel.CRITICAL;
    }
}
