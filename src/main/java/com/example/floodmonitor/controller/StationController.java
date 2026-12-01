package com.example.floodmonitor.controller;

import com.example.floodmonitor.model.Alert;
import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.MeasurementStatistics;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.service.MeasurementFilter;
import com.example.floodmonitor.service.StationService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(path = "/api/v1", produces = {MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_XML_VALUE})
public class StationController {
    private final StationService stations;

    public StationController(StationService stations) {
        this.stations = stations;
    }

    @GetMapping("/stations")
    public List<Station> getStations(@RequestParam(required = false) String river,
                                     @RequestParam(required = false) Boolean isActive,
                                     @RequestParam(required = false) String warningLevel) {
        return stations.findStations(river, isActive, MeasurementFilter.parseWarningLevel(warningLevel));
    }

    @GetMapping("/stations/{stationId}")
    public Station getStation(@PathVariable String stationId) {
        return stations.findStation(stationId);
    }

    @GetMapping("/stations/{stationId}/measurements/latest")
    public ResponseEntity<Measurement> getLatest(@PathVariable String stationId) {
        return stations.findLatest(stationId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/stations/{stationId}/measurements")
    public List<Measurement> getHistory(@PathVariable String stationId,
                                        @RequestParam(required = false) String from,
                                        @RequestParam(required = false) String to,
                                        @RequestParam(required = false) String limit,
                                        @RequestParam(required = false) String warningLevel) {
        return stations.findHistory(stationId, MeasurementFilter.parse(from, to, limit, warningLevel));
    }

    @GetMapping("/stations/{stationId}/statistics")
    public MeasurementStatistics getStatistics(@PathVariable String stationId,
                                               @RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to) {
        return stations.calculateStatistics(stationId, MeasurementFilter.parse(from, to, null, null));
    }

    @GetMapping("/alerts")
    public List<Alert> getAlerts(@RequestParam(required = false) String river,
                                @RequestParam(required = false) String warningLevel) {
        return stations.findAlerts(river, MeasurementFilter.parseWarningLevel(warningLevel));
    }
}
