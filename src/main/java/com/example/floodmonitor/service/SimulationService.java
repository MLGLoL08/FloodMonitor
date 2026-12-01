package com.example.floodmonitor.service;

import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.StationStatus;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.repository.MeasurementRepository;
import com.example.floodmonitor.repository.StationRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

@Service
@ConditionalOnProperty(name = "simulation.enabled", havingValue = "true", matchIfMissing = true)
public class SimulationService {
    private final StationRepository stations;
    private final MeasurementRepository measurements;
    private final WarningService warnings;
    private final Clock clock;

    public SimulationService(StationRepository stations, MeasurementRepository measurements,
                             WarningService warnings, Clock clock) {
        this.stations = stations;
        this.measurements = measurements;
        this.warnings = warnings;
        this.clock = clock;
    }

    @PostConstruct
    @Scheduled(initialDelayString = "${simulation.interval}",
               fixedDelayString = "${simulation.interval}")
    void simulate() {
        Instant timestamp = clock.instant();
        for (Station station : stations.findAll()) {
            if (!station.isActive()) {
                continue;
            }
            Measurement previous = measurements.findLatest(station.id()).orElse(null);
            if (previous == null || previous.status() != StationStatus.OFFLINE) {
                measurements.save(nextMeasurement(station, previous, timestamp));
            }
        }
    }

    private Measurement nextMeasurement(Station station, Measurement previous, Instant timestamp) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double rainfall;
        double waterLevel;
        double temperature;
        int batteryLevel;
        if (previous == null) {
            rainfall = random.nextDouble(0, 4);
            waterLevel = station.normalWaterLevel();
            temperature = random.nextDouble(9, 17);
            batteryLevel = random.nextInt(65, 101);
        } else {
            double storm = random.nextDouble() < 0.04 ? random.nextDouble(4, 17) : 0;
            rainfall = Math.max(0, Math.min(60, previous.rainfall() * 0.92 + storm + random.nextDouble(-0.9, 0.9)));
            double returnToNormal = (station.normalWaterLevel() - previous.waterLevel()) * 0.025;
            waterLevel = Math.max(0, previous.waterLevel() + returnToNormal
                    + (rainfall - 2) * 0.50 + random.nextDouble(-1.5, 1.5));
            temperature = Math.max(-15, Math.min(35, previous.temperature() + random.nextDouble(-0.2, 0.2)));
            batteryLevel = nextBatteryLevel(previous, random);
        }
        waterLevel = round(waterLevel);
        StationStatus status = stationStatus(batteryLevel, previous);
        double relativeLevel = waterLevel / station.normalWaterLevel();
        double flowRate = 2.2 * station.normalWaterLevel() * Math.pow(relativeLevel, 1.4);
        WarningLevel warning = status == StationStatus.OFFLINE
                ? WarningLevel.UNKNOWN : warnings.calculate(station, waterLevel);
        return new Measurement(station.id(), timestamp, waterLevel, round(flowRate), round(rainfall),
                round(temperature), batteryLevel, status, warning);
    }

    private StationStatus stationStatus(int batteryLevel, Measurement previous) {
        if (batteryLevel == 0) {
            return StationStatus.OFFLINE;
        }
        boolean charging = previous != null && previous.status() == StationStatus.MAINTENANCE;
        return batteryLevel <= 15 || (charging && batteryLevel < 30)
                ? StationStatus.MAINTENANCE : StationStatus.ONLINE;
    }

    private int nextBatteryLevel(Measurement previous, ThreadLocalRandom random) {
        if (previous.status() == StationStatus.MAINTENANCE) {
            return Math.min(100, previous.batteryLevel() + 5);
        }
        if (random.nextDouble() < 0.001) {
            return 0;
        }
        int chargeUsed = random.nextDouble() < 0.12 ? random.nextInt(1, 4) : 0;
        return Math.max(0, previous.batteryLevel() - chargeUsed);
    }

    private double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
