package com.example.floodmonitor.model;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

import java.time.Instant;

@JacksonXmlRootElement(localName = "measurement")
public record Measurement(
        String stationId,
        Instant timestamp,
        double waterLevel,
        double flowRate,
        double rainfall,
        double temperature,
        int batteryLevel,
        StationStatus status,
        WarningLevel warningLevel
) {
}
