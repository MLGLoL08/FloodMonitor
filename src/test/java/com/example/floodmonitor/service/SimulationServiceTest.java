package com.example.floodmonitor.service;

import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.StationStatus;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.repository.MeasurementRepository;
import com.example.floodmonitor.repository.StationRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationServiceTest {
    @Test
    void growsHistoryForActiveStationsAndSkipsOfflineStations() {
        StationRepository stations = new StationRepository();
        MeasurementRepository history = new MeasurementRepository();
        WarningService warnings = new WarningService();
        Instant start = Instant.parse("2026-05-01T10:15:00Z");
        history.save(new Measurement("ST-002", start.minusSeconds(10), 150, 330, 2, 14,
                0, StationStatus.OFFLINE, WarningLevel.UNKNOWN));

        new SimulationService(stations, history, warnings, Clock.fixed(start, ZoneOffset.UTC)).simulate();
        Instant next = start.plusSeconds(10);
        new SimulationService(stations, history, warnings, Clock.fixed(next, ZoneOffset.UTC)).simulate();

        assertTrue(history.findAll("ST-005").isEmpty());
        assertEquals(1, history.findAll("ST-002").size());
        List<Measurement> readings = history.findAll("ST-001");
        assertEquals(2, readings.size());
        Measurement latest = readings.get(0);
        Measurement first = readings.get(1);
        Station station = stations.findById("ST-001").orElseThrow();
        assertEquals(next, latest.timestamp());
        assertEquals(station.normalWaterLevel(), first.waterLevel());
        assertTrue(latest.waterLevel() >= 0);
        assertTrue(Math.abs(latest.waterLevel() - first.waterLevel()) < 15);
        assertTrue(latest.batteryLevel() >= 0 && latest.batteryLevel() <= 100);
        assertEquals(Math.signum(latest.waterLevel() - first.waterLevel()),
                Math.signum(latest.flowRate() - first.flowRate()));
    }
}
