package com.example.floodmonitor.service;

import com.example.floodmonitor.error.ApiException;
import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.WarningLevel;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.format.DateTimeParseException;

public record MeasurementFilter(Instant from, Instant to, int limit, WarningLevel warningLevel) {
    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 1000;

    public static MeasurementFilter parse(String from, String to, String limit, String warningLevel) {
        Instant start = parseInstant(from, "from");
        Instant end = parseInstant(to, "to");
        if (start != null && end != null && start.isAfter(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "from darf nicht nach to liegen.");
        }
        return new MeasurementFilter(start, end, parseLimit(limit), parseWarningLevel(warningLevel));
    }

    public boolean matches(Measurement measurement) {
        return (from == null || !measurement.timestamp().isBefore(from))
                && (to == null || !measurement.timestamp().isAfter(to))
                && (warningLevel == null || measurement.warningLevel() == warningLevel);
    }

    public static WarningLevel parseWarningLevel(String value) {
        if (value == null) {
            return null;
        }
        try {
            return WarningLevel.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "warningLevel muss NORMAL, WARNING, CRITICAL oder UNKNOWN sein.");
        }
    }

    private static Instant parseInstant(String value, String parameter) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    parameter + " muss ein ISO-8601-Zeitpunkt mit Zeitzone sein.");
        }
    }

    private static int parseLimit(String value) {
        if (value == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int limit = Integer.parseInt(value);
            if (limit >= 1 && limit <= MAX_LIMIT) {
                return limit;
            }
        } catch (NumberFormatException ex) {
            // A malformed number and an out-of-range value have the same API error.
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "limit muss eine ganze Zahl zwischen 1 und 1000 sein.");
    }
}
