package com.example.floodmonitor.model;

import java.time.Instant;

public record Alert(
        String stationId,
        String stationName,
        String river,
        Instant timestamp,
        double waterLevel,
        WarningLevel warningLevel
) {
}
