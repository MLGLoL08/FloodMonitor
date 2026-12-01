package com.example.floodmonitor.service;

import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.WarningLevel;
import org.springframework.stereotype.Service;

@Service
public class WarningService {
    public WarningLevel calculate(Station station, double waterLevel) {
        if (!Double.isFinite(waterLevel) || waterLevel < 0) {
            return WarningLevel.UNKNOWN;
        }
        if (waterLevel >= station.criticalWaterLevel()) {
            return WarningLevel.CRITICAL;
        }
        if (waterLevel >= station.warningWaterLevel()) {
            return WarningLevel.WARNING;
        }
        return WarningLevel.NORMAL;
    }
}
