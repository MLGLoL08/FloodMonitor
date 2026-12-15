package com.example.floodmonitor.grpc;

import com.example.floodmonitor.model.StationStatus;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.proto.v1.*;
import com.example.floodmonitor.repository.MeasurementRepository;
import com.example.floodmonitor.repository.StationRepository;
import com.example.floodmonitor.service.StationService;
import com.example.floodmonitor.service.WarningService;
import com.google.protobuf.Descriptors;
import com.google.protobuf.DynamicMessage;
import com.google.protobuf.Timestamp;
import io.grpc.*;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.*;

import static com.example.floodmonitor.proto.v1.WarningLevel.*;
import static io.grpc.Status.Code.*;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FloodGrpcTest {
    private static final Instant NOW = Instant.parse("2026-05-01T10:15:00.123456789Z");
    private static final String WIEN = "ST-001";
    private final StationRepository stations = new StationRepository();
    private final MeasurementRepository history = new MeasurementRepository();
    private final ExecutorService workers = Executors.newFixedThreadPool(2);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private Server server;
    private ManagedChannel channel;
    private FloodMonitorServiceGrpc.FloodMonitorServiceBlockingStub stub;
    private FloodMonitorServiceGrpc.FloodMonitorServiceStub async;

    @BeforeEach
    void start() throws IOException {
        String name = InProcessServerBuilder.generateName();
        var service = new StationService(stations, history, clock, 10_000) {
            @Override
            public com.example.floodmonitor.model.Station findStation(String id) {
                if ("delayed".equals(id)) {
                    entered.countDown();
                    try {
                        release.await(5, SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
                return super.findStation(id);
            }
        };
        server = InProcessServerBuilder.forName(name).executor(workers)
                .addService(new FloodGrpcService(service, clock, workers)).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        stub = FloodMonitorServiceGrpc.newBlockingStub(channel).withDeadlineAfter(5, SECONDS);
        async = FloodMonitorServiceGrpc.newStub(channel);
    }

    @AfterEach
    void stop() throws InterruptedException {
        release.countDown();
        channel.shutdownNow().awaitTermination(2, SECONDS);
        server.shutdownNow().awaitTermination(2, SECONDS);
        workers.shutdownNow();
    }

    private void save(String id, int seconds, double level) {
        WarningLevel warning = new WarningService().calculate(stations.findById(id).orElseThrow(), level);
        history.save(new com.example.floodmonitor.model.Measurement(id, NOW.plusSeconds(seconds),
                level, 550.1, 2.3, 10.5, 80, StationStatus.MAINTENANCE, warning));
    }

    private static void expect(Status.Code code, Executable call) {
        assertThat(assertThrows(StatusRuntimeException.class, call).getStatus().getCode()).isEqualTo(code);
    }

    @Test
    void listsAllStationsAndDistinguishesFalseFromAbsent() {
        var request = ListStationsRequest.newBuilder();
        var all = stub.listStations(request.build());
        assertThat(all.getStationsCount()).isEqualTo(5);
        assertThat(all.hasGeneratedAt()).isTrue();
        assertThat(stub.listStations(request.setIsActive(false).build()).getStationsList())
                .extracting(Station::getId).containsExactly("ST-005");
        save(WIEN, 0, 400);
        assertThat(stub.listStations(request.setIsActive(true).setRiver("donau")
                .setWarningLevel(WARNING_LEVEL_CRITICAL).build()).getStationsList())
                .extracting(Station::getId).containsExactly(WIEN);
    }

    @Test
    void olderSchemaCanReadStationListWithoutGeneratedAt() throws Exception {
        var current = stub.listStations(ListStationsRequest.getDefaultInstance());
        var descriptor = ListStationsResponse.getDescriptor();
        var oldFile = descriptor.getFile().toProto().toBuilder();
        var oldResponse = oldFile.getMessageTypeBuilder(descriptor.getIndex());
        oldResponse.removeField(descriptor.findFieldByNumber(2).getIndex());
        var oldSchema = Descriptors.FileDescriptor.buildFrom(oldFile.build(),
                new Descriptors.FileDescriptor[]{Timestamp.getDescriptor().getFile()})
                .findMessageTypeByName("ListStationsResponse");

        var oldView = DynamicMessage.parseFrom(oldSchema, current.toByteArray());
        assertThat(oldView.getRepeatedFieldCount(oldSchema.findFieldByNumber(1))).isEqualTo(5);
        assertThat(oldView.getUnknownFields().hasField(2)).isTrue();
        var oldBytes = oldView.toBuilder().setUnknownFields(com.google.protobuf.UnknownFieldSet.getDefaultInstance())
                .build().toByteArray();
        var newView = ListStationsResponse.parseFrom(oldBytes);
        assertThat(newView.hasGeneratedAt()).isFalse();
        assertThat(newView.getStationsList()).isEqualTo(current.getStationsList());
    }

    @Test
    void getsStationAndHandlesMissingData() {
        var request = GetStationRequest.newBuilder();
        var station = stub.getStation(request.setStationId(WIEN).build());
        assertThat(station.getLocation().getLatitude()).isEqualTo(48.2082);
        assertThat(station.getCriticalWaterLevel()).isEqualTo(400);
        expect(NOT_FOUND, () -> stub.getStation(request.setStationId("ST-999").build()));
        expect(INVALID_ARGUMENT, () -> stub.getStation(request.setStationId(" ").build()));
        expect(NOT_FOUND, () -> stub.getLatestMeasurement(
                GetLatestMeasurementRequest.newBuilder().setStationId(WIEN).build()));
    }

    @Test
    void latestStoredPreservesNanosAndEnumsEvenWhenStale() {
        save(WIEN, -50, 200);
        save(WIEN, -31, 400);
        var latest = stub.getLatestMeasurement(GetLatestMeasurementRequest.newBuilder().setStationId(WIEN).build());
        assertThat(latest.getTimestamp().getSeconds()).isEqualTo(NOW.minusSeconds(31).getEpochSecond());
        assertThat(latest.getTimestamp().getNanos()).isEqualTo(123456789);
        assertThat(latest.getStatus()).isEqualTo(com.example.floodmonitor.proto.v1.StationStatus.STATION_STATUS_MAINTENANCE);
        assertThat(latest.getWarningLevel()).isEqualTo(WARNING_LEVEL_CRITICAL);
        assertThat(stub.listStations(ListStationsRequest.newBuilder().setWarningLevel(WARNING_LEVEL_UNKNOWN)
                .build()).getStationsCount()).isEqualTo(5);
    }

    @Test
    void alertsUseFreshLatestMeasurementsAndBothFilters() {
        save(WIEN, -30, 300);
        save("ST-002", -31, 375);
        save("ST-003", 0, 310);
        save("ST-004", -10, 360);
        save("ST-004", 0, 120);
        var request = ListAlertsRequest.newBuilder();
        assertThat(stub.listAlerts(request.build()).getAlertsList()).extracting(Measurement::getStationId)
                .containsExactly("ST-003", WIEN);
        assertThat(stub.listAlerts(request.setRiver("Donau").setWarningLevel(WARNING_LEVEL_WARNING)
                .build()).getAlerts(0).getFlowRate()).isEqualTo(550.1);
        assertThat(stub.listAlerts(request.setWarningLevel(WARNING_LEVEL_CRITICAL).build()).getAlertsCount()).isZero();
    }

    private ListMeasurementsRequest.Builder query() {
        return ListMeasurementsRequest.newBuilder().setStationId(WIEN);
    }

    @Test
    void inclusiveRangeNewestFirstAndEmptyResult() {
        save(WIEN, -2, 100);
        save(WIEN, -1, 300);
        save(WIEN, 0, 400);
        var request = query().setFrom(FloodMapper.timestamp(NOW.minusSeconds(1))).setTo(FloodMapper.timestamp(NOW));
        assertThat(stub.listMeasurements(request.build()).getMeasurementsList())
                .extracting(Measurement::getWaterLevel).containsExactly(400.0, 300.0);
        assertThat(stub.listMeasurements(request.setWarningLevel(WARNING_LEVEL_WARNING).build())
                .getMeasurementsCount()).isOne();
        assertThat(stub.listMeasurements(request.setWarningLevel(WARNING_LEVEL_NORMAL).build())
                .getMeasurementsCount()).isZero();
    }

    @Test
    void rejectsInvalidRangesTimestampsAndFilters() {
        expect(INVALID_ARGUMENT, () -> stub.listMeasurements(query().setFrom(FloodMapper.timestamp(NOW))
                .setTo(FloodMapper.timestamp(NOW.minusNanos(1))).build()));
        expect(INVALID_ARGUMENT, () -> stub.listMeasurements(query().setFrom(
                Timestamp.newBuilder().setNanos(-1)).build()));
        expect(INVALID_ARGUMENT, () -> stub.listMeasurements(query().setWarningLevelValue(99).build()));
        expect(INVALID_ARGUMENT, () -> stub.listStations(ListStationsRequest.newBuilder()
                .setWarningLevel(WARNING_LEVEL_UNSPECIFIED).build()));
        expect(INVALID_ARGUMENT, () -> stub.listAlerts(ListAlertsRequest.newBuilder().setRiver("").build()));
    }

    @Test
    void defaultAndExplicitLimits() {
        for (int i = 0; i <= 1000; i++) {
            save(WIEN, -i, 200);
        }
        assertThat(stub.listMeasurements(query().build()).getMeasurementsCount()).isEqualTo(100);
        assertThat(stub.listMeasurements(query().setLimit(1).build()).getMeasurementsCount()).isOne();
        assertThat(stub.listMeasurements(query().setLimit(1000).build()).getMeasurementsCount()).isEqualTo(1000);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1001})
    void rejectsInvalidLimits(int limit) {
        expect(INVALID_ARGUMENT, () -> stub.listMeasurements(query().setLimit(limit).build()));
    }

    @Test
    void delayedUnaryCallExceedsDeadline() throws Exception {
        var call = FloodMonitorServiceGrpc.newFutureStub(channel).withDeadlineAfter(500, TimeUnit.MILLISECONDS)
                .getStation(GetStationRequest.newBuilder().setStationId("delayed").build());
        assertThat(entered.await(2, SECONDS)).isTrue();
        var failure = assertThrows(ExecutionException.class, () -> call.get(2, SECONDS));
        assertThat(Status.fromThrowable(failure).getCode()).isEqualTo(DEADLINE_EXCEEDED);
    }

    private static class Receiver implements ClientResponseObserver<SubscribeMeasurementsRequest, Measurement> {
        final BlockingQueue<Measurement> values = new LinkedBlockingQueue<>();
        final CompletableFuture<Status.Code> end = new CompletableFuture<>();
        ClientCallStreamObserver<SubscribeMeasurementsRequest> call;

        @Override public void beforeStart(ClientCallStreamObserver<SubscribeMeasurementsRequest> stream) {
            call = stream;
        }

        @Override public void onNext(Measurement value) {
            values.add(value);
        }

        @Override public void onError(Throwable error) {
            end.complete(Status.fromThrowable(error).getCode());
        }

        @Override public void onCompleted() {
            end.complete(OK);
        }
    }

    private SubscribeMeasurementsRequest.Builder subscription() {
        return SubscribeMeasurementsRequest.newBuilder().setStationId(WIEN);
    }

    private void subscribers(int expected) {
        await().atMost(2, SECONDS).until(() -> history.subscriberCount() == expected);
    }

    @Test
    void sharedStreamFiltersOnlyNewValuesAndReleasesCancelledCalls() throws Exception {
        save(WIEN, -4, 310);
        var filtered = new Receiver();
        var all = new Receiver();
        async.subscribeMeasurements(subscription().setWarningLevel(WARNING_LEVEL_WARNING).build(), filtered);
        async.subscribeMeasurements(subscription().build(), all);
        subscribers(2);
        save("ST-002", -3, 300);
        save(WIEN, -2, 400);
        save(WIEN, -1, 320);
        save(WIEN, 0, 330);
        assertThat(all.values.poll(2, SECONDS).getWaterLevel()).isEqualTo(400);
        var first = filtered.values.poll(2, SECONDS);
        assertThat(first.getWaterLevel()).isEqualTo(320);
        assertThat(all.values.poll(2, SECONDS)).isEqualTo(first);
        assertThat(filtered.values.poll(2, SECONDS).getWaterLevel()).isEqualTo(330);
        filtered.call.cancel("fertig", null);
        assertThat(filtered.end.get(2, SECONDS)).isEqualTo(CANCELLED);
        subscribers(1);
        save(WIEN, 1, 340);
        assertThat(all.values.poll(2, SECONDS).getWaterLevel()).isEqualTo(330);
        assertThat(all.values.poll(2, SECONDS).getWaterLevel()).isEqualTo(340);
        assertThat(filtered.values).isEmpty();
        all.call.cancel("fertig", null);
        subscribers(0);
    }

    @Test
    void invalidSubscriptionFailsBeforeRegistration() throws Exception {
        var receiver = new Receiver();
        async.subscribeMeasurements(subscription().clearStationId().build(), receiver);
        assertThat(receiver.end.get(2, SECONDS)).isEqualTo(INVALID_ARGUMENT);
        var unknown = new Receiver();
        async.subscribeMeasurements(subscription().setStationId("missing").build(), unknown);
        assertThat(unknown.end.get(2, SECONDS)).isEqualTo(NOT_FOUND);
        subscribers(0);
    }

    @Test
    void deadlineAlsoRemovesSubscription() throws Exception {
        var receiver = new Receiver();
        async.withDeadlineAfter(1, SECONDS).subscribeMeasurements(subscription().build(), receiver);
        subscribers(1);
        assertThat(receiver.end.get(3, SECONDS)).isEqualTo(DEADLINE_EXCEEDED);
        subscribers(0);
    }

    @Test
    void slowSubscriberIsDisconnectedWhenBufferFills() throws Exception {
        var receiver = new Receiver() {
            @Override public void beforeStart(ClientCallStreamObserver<SubscribeMeasurementsRequest> stream) {
                stream.disableAutoRequestWithInitial(0);
            }
        };
        async.subscribeMeasurements(subscription().build(), receiver);
        subscribers(1);
        for (int i = 0; i <= MeasurementStream.CAPACITY; i++) {
            save(WIEN, i, 300);
        }
        assertThat(receiver.end.get(2, SECONDS)).isEqualTo(RESOURCE_EXHAUSTED);
        subscribers(0);
    }
}
