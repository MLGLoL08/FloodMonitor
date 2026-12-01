package com.example.floodmonitor.repository;

import com.example.floodmonitor.model.Location;
import com.example.floodmonitor.model.Station;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class StationRepository {
    private final List<Station> stations = List.of(
            new Station("ST-001", "Station Wien", "Donau",
                    new Location(48.2082, 16.3738), 200, 300, 400, true),
            new Station("ST-002", "Station Linz", "Donau",
                    new Location(48.3069, 14.2858), 150, 265, 375, true),
            new Station("ST-003", "Station Salzburg", "Salzach",
                    new Location(47.8095, 13.0550), 100, 200, 300, true),
            new Station("ST-004", "Station Graz", "Mur",
                    new Location(47.0707, 15.4395), 120, 230, 340, true),
            new Station("ST-005", "Station Innsbruck", "Inn",
                    new Location(47.2692, 11.4041), 180, 280, 390, false)
    );

    public List<Station> findAll() {
        return stations;
    }

    public Optional<Station> findById(String id) {
        // Keep the numeric IDs from the starter project usable in requests.
        String stationId = id.matches("[1-5]") ? "ST-00" + id : id;
        return stations.stream().filter(station -> station.id().equals(stationId)).findFirst();
    }
}
