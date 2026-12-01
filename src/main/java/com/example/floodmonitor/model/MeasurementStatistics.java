package com.example.floodmonitor.model;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

@JacksonXmlRootElement(localName = "statistics")
public record MeasurementStatistics(
        String stationId,
        Double minWaterLevel,
        Double maxWaterLevel,
        Double averageWaterLevel,
        Double averageFlowRate,
        double rainfallSum,
        int measurementCount,
        int warningCount,
        int criticalWarningCount
) {
}
