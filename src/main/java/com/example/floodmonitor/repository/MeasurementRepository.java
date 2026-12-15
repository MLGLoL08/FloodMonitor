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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

@Repository
public class MeasurementRepository {
    private static final int CAPACITY_PER_STATION = 10_000;

    private final Map<String, NavigableMap<Instant, Measurement>> historyByStation = new HashMap<>();
    private final List<Consumer<Measurement>> listeners = new CopyOnWriteArrayList<>();

    public synchronized Runnable onSave(Consumer<Measurement> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public int subscriberCount() {
        return listeners.size();
    }

    public synchronized void save(Measurement measurement) {
        NavigableMap<Instant, Measurement> history = historyByStation.computeIfAbsent(
                measurement.stationId(), ignored -> new TreeMap<>());
        history.put(measurement.timestamp(), measurement);
        if (history.size() > CAPACITY_PER_STATION) {
            history.pollFirstEntry();
        }
        // Keep registration and delivery ordered. Listeners only enqueue, never write to the network here.
        listeners.forEach(listener -> listener.accept(measurement));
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
