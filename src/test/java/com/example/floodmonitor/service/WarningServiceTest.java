package com.example.floodmonitor.service;

import com.example.floodmonitor.model.Location;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.WarningLevel;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WarningServiceTest {
    private final WarningService service = new WarningService();
    private final Station station = new Station("TEST", "Teststation", "Donau",
            new Location(0, 0), 200, 300, 400, true);

    @ParameterizedTest
    @CsvSource({"299.9,NORMAL", "300,WARNING", "399.9,WARNING", "400,CRITICAL", "-1,UNKNOWN", "NaN,UNKNOWN"})
    void classifiesAtBothThresholds(double waterLevel, WarningLevel expected) {
        assertEquals(expected, service.calculate(station, waterLevel));
    }
}
