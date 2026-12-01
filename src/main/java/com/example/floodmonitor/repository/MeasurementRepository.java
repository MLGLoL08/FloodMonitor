package com.example.floodmonitor.repository;

import com.example.floodmonitor.model.Measurement;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

@Repository
public class MeasurementRepository {
    private static final int CAPACITY_PER_STATION = 10_000;

    private final Map<String, NavigableMap<Instant, Measurement>> historyByStation = new HashMap<>();

    public synchronized void save(Measurement measurement) {
        NavigableMap<Instant, Measurement> history = historyByStation.computeIfAbsent(
                measurement.stationId(), ignored -> new TreeMap<>());
        history.put(measurement.timestamp(), measurement);
        if (history.size() > CAPACITY_PER_STATION) {
            history.pollFirstEntry();
        }
    }

    public synchronized Optional<Measurement> findLatest(String stationId) {
        NavigableMap<Instant, Measurement> history = historyByStation.get(stationId);
        return history == null ? Optional.empty() : Optional.of(history.lastEntry().getValue());
    }

    public synchronized List<Measurement> findAll(String stationId) {
        NavigableMap<Instant, Measurement> history = historyByStation.get(stationId);
        return history == null ? List.of() : List.copyOf(history.descendingMap().values());
    }
}
