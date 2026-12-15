package com.example.floodmonitor;

import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.StationStatus;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.repository.MeasurementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

@SpringBootTest(properties = {"simulation.enabled=false", "grpc.port=0"})
@AutoConfigureMockMvc
class StationApiTest {
    private static final Instant NOW = Instant.parse("2026-05-01T10:15:00Z");
    private static final String ROOT = "/api/v1";
    private static final String VIENNA = ROOT + "/stations/ST-001";
    private static final String HISTORY = VIENNA + "/measurements";

    @Autowired MockMvc mvc;
    @Autowired MeasurementRepository measurements;

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @BeforeEach
    void seedWhenEmpty() {
        if (measurements.findLatest("ST-001").isEmpty()) {
            measurements.save(measurement("ST-001", NOW.minusSeconds(30), 200, 1, WarningLevel.NORMAL));
            measurements.save(measurement("ST-001", NOW.minusSeconds(20), 300, 2, WarningLevel.WARNING));
            measurements.save(measurement("ST-001", NOW.minusSeconds(10), 400, 3, WarningLevel.CRITICAL));
            measurements.save(measurement("ST-002", NOW.minusSeconds(60), 375, 4, WarningLevel.CRITICAL));
            measurements.save(measurement("ST-003", NOW, 200, 5, WarningLevel.WARNING));
        }
    }

    @Test
    void listsAllStationsAsDefaultJson() throws Exception {
        mvc.perform(get(ROOT + "/stations"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].id").value("ST-001"))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[0].location.latitude").value(48.2082));
    }

    @Test
    void listsAllStationsAsXml() throws Exception {
        mvc.perform(get(ROOT + "/stations").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(xpath("count(/*/*)").number(5.0))
                .andExpect(xpath("/*/*[1]/id").string("ST-001"))
                .andExpect(xpath("/*/*[1]/location/latitude").string("48.2082"));
    }

    @Test
    void returnsExistingStation() throws Exception {
        mvc.perform(get(VIENNA).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.river").value("Donau"))
                .andExpect(jsonPath("$.criticalWaterLevel").value(400));
    }

    @Test
    void reportsUnknownStationAsJson() throws Exception {
        mvc.perform(get(ROOT + "/stations/ST-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Station ST-999 wurde nicht gefunden."))
                .andExpect(jsonPath("$.path").value(ROOT + "/stations/ST-999"))
                .andExpect(jsonPath("$.timestamp").value(NOW.toString()))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void returnsLatestMeasurementAsJsonAndXml() throws Exception {
        String timestamp = NOW.minusSeconds(10).toString();
        mvc.perform(get(HISTORY + "/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timestamp").value(timestamp))
                .andExpect(jsonPath("$.waterLevel").value(400))
                .andExpect(jsonPath("$.warningLevel").value("CRITICAL"));
        mvc.perform(get(HISTORY + "/latest").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isOk())
                .andExpect(xpath("/measurement/timestamp").string(timestamp))
                .andExpect(xpath("/measurement/warningLevel").string("CRITICAL"));
    }

    @Test
    void usesInclusiveTimeRangeNewestFirst() throws Exception {
        mvc.perform(get(HISTORY).param("from", NOW.minusSeconds(20).toString())
                        .param("to", NOW.minusSeconds(10).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].warningLevel").value("CRITICAL"))
                .andExpect(jsonPath("$[1].warningLevel").value("WARNING"));
    }

    @Test
    void rejectsInvertedTimeRangeAsXml() throws Exception {
        mvc.perform(get(HISTORY).param("from", NOW.toString()).param("to", NOW.minusSeconds(20).toString())
                        .accept(MediaType.APPLICATION_XML))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(xpath("/apiError/status").number(400.0))
                .andExpect(xpath("/apiError/message").string("from darf nicht nach to liegen."));
    }

    @Test
    void rejectsUnsupportedFormatWithJsonError() throws Exception {
        mvc.perform(get(ROOT + "/stations").accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(406));
    }

    @Test
    void respectsAcceptWeightsAndSpecificExclusions() throws Exception {
        mvc.perform(get(ROOT + "/stations").header("Accept", "application/json;q=0.2, application/xml;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML));
        mvc.perform(get(ROOT + "/stations").header("Accept", "application/json;q=0, */*;q=0.5"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML));
        mvc.perform(get(ROOT + "/stations").header("Accept", "application/json;q=0"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));
    }

    @Test
    @DirtiesContext
    void enforcesMaximumAndCapsResultAtRequestedLimit() throws Exception {
        for (int i = 0; i < 1001; i++) {
            measurements.save(measurement("ST-004", NOW.minusMillis(1000 - i), 120, 0, WarningLevel.NORMAL));
        }
        String path = ROOT + "/stations/ST-004/measurements";
        mvc.perform(get(path))
                .andExpect(jsonPath("$", hasSize(100)));
        mvc.perform(get(path).param("limit", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1000)));
        mvc.perform(get(path).param("limit", "1001"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "abc", ""})
    void rejectsInvalidLimits(String value) throws Exception {
        mvc.perform(get(HISTORY).param("limit", value)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidDateWarningAndActiveFlag() throws Exception {
        mvc.perform(get(HISTORY).param("from", "2026-99-01")).andExpect(status().isBadRequest());
        mvc.perform(get(HISTORY).param("warningLevel", "HIGH")).andExpect(status().isBadRequest());
        mvc.perform(get(ROOT + "/stations").param("isActive", "vielleicht")).andExpect(status().isBadRequest());
    }

    @Test
    void combinesStationHistoryAndAlertFilters() throws Exception {
        mvc.perform(get(ROOT + "/stations").param("river", "donau").param("isActive", "true")
                        .param("warningLevel", "CRITICAL"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("ST-001"));
        mvc.perform(get(HISTORY).param("warningLevel", "WARNING"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].waterLevel").value(300));
        mvc.perform(get(ROOT + "/alerts").param("river", "Donau").param("warningLevel", "CRITICAL"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].stationId").value("ST-001"));
    }

    @Test
    void returnsNoCurrentMeasurementForInactiveAndStaleStations() throws Exception {
        mvc.perform(get(ROOT + "/stations/ST-005/measurements/latest")).andExpect(status().isNoContent());
        mvc.perform(get(ROOT + "/stations/ST-002/measurements/latest")).andExpect(status().isNoContent());
        mvc.perform(get(ROOT + "/stations").param("isActive", "false").param("warningLevel", "UNKNOWN"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("ST-005"));
    }

    @Test
    void calculatesStatisticsForSelectedPeriod() throws Exception {
        mvc.perform(get(VIENNA + "/statistics").param("from", NOW.minusSeconds(20).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minWaterLevel").value(300))
                .andExpect(jsonPath("$.maxWaterLevel").value(400))
                .andExpect(jsonPath("$.averageWaterLevel").value(350))
                .andExpect(jsonPath("$.averageFlowRate").value(700))
                .andExpect(jsonPath("$.rainfallSum").value(5))
                .andExpect(jsonPath("$.measurementCount").value(2))
                .andExpect(jsonPath("$.warningCount").value(1))
                .andExpect(jsonPath("$.criticalWarningCount").value(1));
    }

    private static Measurement measurement(String stationId, Instant timestamp, double waterLevel, double rainfall,
                                           WarningLevel warningLevel) {
        return new Measurement(stationId, timestamp, waterLevel, waterLevel * 2, rainfall, 14,
                80, StationStatus.ONLINE, warningLevel);
    }
}
