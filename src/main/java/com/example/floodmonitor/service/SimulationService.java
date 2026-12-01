package com.example.floodmonitor.service;

import com.example.floodmonitor.model.Location;
import com.example.floodmonitor.model.Station;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static java.util.Arrays.stream;

@Service
public class SimulationService {

    public List<Station> generateStations() {
        return List.of(new Station("1", "Station Vienna", "Danube", new Location(48.2082, 16.3738), 2.0, 5.0, 6.0, true),
                        new Station("2", "Station Linz", "Danube", new Location(48.3069, 14.2858), 1.5, 4.0, 5.0, true),
                        new Station("3", "Station Salzburg", "Salzach", new Location(47.8095, 13.0550), 1.0, 3.5, 4.5, true),
                        new Station("4", "Station Graz", "Mur", new Location(47.0707, 15.4395), 1.2, 3.8, 4.8, true),
                        new Station("5", "Station Innsbruck", "Inn", new Location(47.2692, 11.4041), 1.8, 4.5, 5.5, true));
    }

    public Optional<Station> getStationById(String id) {
        return generateStations().stream()
                .filter(station -> station.id().equals(id))
                .findFirst();
    }
}
