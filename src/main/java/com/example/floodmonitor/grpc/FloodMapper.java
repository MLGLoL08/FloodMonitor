package com.example.floodmonitor.grpc;

import com.example.floodmonitor.error.ApiException;
import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.Station;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.proto.v1.ListMeasurementsRequest;
import com.example.floodmonitor.proto.v1.Location;
import com.example.floodmonitor.proto.v1.StationStatus;
import com.example.floodmonitor.service.MeasurementFilter;
import com.google.protobuf.Timestamp;
import com.google.protobuf.util.Timestamps;

import java.time.Instant;

final class FloodMapper {
    private FloodMapper() {}

    static Timestamp timestamp(Instant time) {
        return Timestamp.newBuilder().setSeconds(time.getEpochSecond()).setNanos(time.getNano()).build();
    }

    private static Instant instant(Timestamp time) {
        if (!Timestamps.isValid(time)) {
            throw new ApiException(ApiException.Kind.INVALID_ARGUMENT, "Ungültiger Protobuf-Zeitstempel.");
        }
        return Instant.ofEpochSecond(time.getSeconds(), time.getNanos());
    }

    static com.example.floodmonitor.proto.v1.Station station(Station value) {
        return com.example.floodmonitor.proto.v1.Station.newBuilder()
                .setId(value.id()).setName(value.name()).setRiver(value.river())
                .setLocation(Location.newBuilder().setLatitude(value.location().latitude())
                        .setLongitude(value.location().longitude()))
                .setNormalWaterLevel(value.normalWaterLevel())
                .setWarningWaterLevel(value.warningWaterLevel())
                .setCriticalWaterLevel(value.criticalWaterLevel())
                .setIsActive(value.isActive()).build();
    }

    static com.example.floodmonitor.proto.v1.Measurement measurement(Measurement value) {
        return com.example.floodmonitor.proto.v1.Measurement.newBuilder()
                .setStationId(value.stationId()).setTimestamp(timestamp(value.timestamp()))
                .setWaterLevel(value.waterLevel()).setFlowRate(value.flowRate())
                .setRainfall(value.rainfall()).setTemperature(value.temperature())
                .setBatteryLevel(value.batteryLevel())
                .setStatus(StationStatus.valueOf("STATION_STATUS_" + value.status().name()))
                .setWarningLevel(com.example.floodmonitor.proto.v1.WarningLevel.valueOf(
                        "WARNING_LEVEL_" + value.warningLevel().name())).build();
    }

    static WarningLevel warning(boolean present, com.example.floodmonitor.proto.v1.WarningLevel level) {
        if (!present) {
            return null;
        }
        return switch (level) {
            case WARNING_LEVEL_NORMAL -> WarningLevel.NORMAL;
            case WARNING_LEVEL_WARNING -> WarningLevel.WARNING;
            case WARNING_LEVEL_CRITICAL -> WarningLevel.CRITICAL;
            case WARNING_LEVEL_UNKNOWN -> WarningLevel.UNKNOWN;
            case WARNING_LEVEL_UNSPECIFIED, UNRECOGNIZED ->
                    throw new ApiException(ApiException.Kind.INVALID_ARGUMENT, "Ungültige Warnstufe.");
        };
    }

    static MeasurementFilter filter(ListMeasurementsRequest request) {
        return new MeasurementFilter(
                request.hasFrom() ? instant(request.getFrom()) : null,
                request.hasTo() ? instant(request.getTo()) : null,
                request.hasLimit() ? request.getLimit() : MeasurementFilter.DEFAULT_LIMIT,
                warning(request.hasWarningLevel(), request.getWarningLevel()));
    }
}
