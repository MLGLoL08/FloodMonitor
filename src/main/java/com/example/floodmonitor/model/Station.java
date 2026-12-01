package com.example.floodmonitor.model;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

@JacksonXmlRootElement(localName = "station")
public record Station(
        String id,
        String name,
        String river,
        Location location,
        double normalWaterLevel,
        double warningWaterLevel,
        double criticalWaterLevel,
        boolean isActive
) {
}
