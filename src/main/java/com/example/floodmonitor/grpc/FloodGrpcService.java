package com.example.floodmonitor.grpc;

import com.example.floodmonitor.error.ApiException;
import com.example.floodmonitor.proto.v1.*;
import com.example.floodmonitor.service.StationService;
import io.grpc.Context;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;

import static com.example.floodmonitor.grpc.FloodMapper.warning;

@Service
class FloodGrpcService extends FloodMonitorServiceGrpc.FloodMonitorServiceImplBase {
    private final StationService stations;
    private final Clock clock;
    private final ExecutorService streamExecutor;

    FloodGrpcService(StationService stations, Clock clock, ExecutorService streamExecutor) {
        this.stations = stations;
        this.clock = clock;
        this.streamExecutor = streamExecutor;
    }

    @Override
    public void listStations(ListStationsRequest request, StreamObserver<ListStationsResponse> response) {
        unary(response, () -> {
            var result = ListStationsResponse.newBuilder();
            stations.findStations(request.hasRiver() ? required(request.getRiver(), "river") : null,
                            request.hasIsActive() ? request.getIsActive() : null,
                            warning(request.hasWarningLevel(), request.getWarningLevel()))
                    .forEach(station -> result.addStations(FloodMapper.station(station)));
            return result.setGeneratedAt(FloodMapper.timestamp(clock.instant())).build();
        });
    }

    @Override
    public void getStation(GetStationRequest request, StreamObserver<Station> response) {
        unary(response, () -> FloodMapper.station(stations.findStation(required(request.getStationId(), "station_id"))));
    }

    @Override
    public void getLatestMeasurement(GetLatestMeasurementRequest request, StreamObserver<Measurement> response) {
        unary(response, () -> FloodMapper.measurement(stations.latestStored(required(request.getStationId(), "station_id"))));
    }

    @Override
    public void listMeasurements(ListMeasurementsRequest request, StreamObserver<ListMeasurementsResponse> response) {
        unary(response, () -> {
            var result = ListMeasurementsResponse.newBuilder();
            stations.findHistory(required(request.getStationId(), "station_id"), FloodMapper.filter(request))
                    .forEach(value -> result.addMeasurements(FloodMapper.measurement(value)));
            return result.build();
        });
    }

    @Override
    public void listAlerts(ListAlertsRequest request, StreamObserver<ListAlertsResponse> response) {
        unary(response, () -> {
            var result = ListAlertsResponse.newBuilder();
            stations.alertMeasurements(request.hasRiver() ? required(request.getRiver(), "river") : null,
                            warning(request.hasWarningLevel(), request.getWarningLevel()))
                    .forEach(value -> result.addAlerts(FloodMapper.measurement(value)));
            return result.build();
        });
    }

    @Override
    public void subscribeMeasurements(SubscribeMeasurementsRequest request, StreamObserver<Measurement> response) {
        try {
            var stream = new MeasurementStream((ServerCallStreamObserver<Measurement>) response, streamExecutor);
            stream.start(stations, required(request.getStationId(), "station_id"),
                    warning(request.hasWarningLevel(), request.getWarningLevel()));
        } catch (RuntimeException ex) {
            response.onError(GrpcErrors.map(ex));
        }
    }

    private static String required(String value, String field) {
        if (value.isBlank()) {
            throw new ApiException(ApiException.Kind.INVALID_ARGUMENT, field + " darf nicht leer sein.");
        }
        return value.strip();
    }

    private static <T> void unary(StreamObserver<T> response, Supplier<T> query) {
        try {
            T result = query.get();
            if (Context.current().isCancelled()) {
                return;
            }
            response.onNext(result);
        } catch (RuntimeException ex) {
            response.onError(GrpcErrors.map(ex));
            return;
        }
        response.onCompleted();
    }
}
