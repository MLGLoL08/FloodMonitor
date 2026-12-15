package com.example.floodmonitor.grpc;

import com.example.floodmonitor.model.Measurement;
import com.example.floodmonitor.model.WarningLevel;
import com.example.floodmonitor.service.StationService;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

final class MeasurementStream {
    static final int CAPACITY = 32;

    private final ServerCallStreamObserver<com.example.floodmonitor.proto.v1.Measurement> response;
    private final Executor executor;
    private final Queue<Measurement> pending = new ArrayDeque<>();
    private Runnable unsubscribe;
    private boolean running;
    private boolean overflow;
    private boolean closed;

    MeasurementStream(ServerCallStreamObserver<com.example.floodmonitor.proto.v1.Measurement> response,
                      Executor executor) {
        this.response = response;
        this.executor = executor;
    }

    synchronized void start(StationService stations, String id, WarningLevel level) {
        response.setOnCancelHandler(this::close);
        response.setOnReadyHandler(this::schedule);
        unsubscribe = stations.subscribe(id, level, this::offer);
        if (response.isCancelled()) {
            close();
        }
    }

    private synchronized void offer(Measurement value) {
        if (closed || overflow) {
            return;
        }
        if (pending.size() == CAPACITY) {
            overflow = true;
        } else {
            pending.add(value);
        }
        schedule();
    }

    // Only one worker owns the observer. Never hold the queue lock during onNext.
    private synchronized void schedule() {
        if (running || closed || pending.isEmpty()) {
            return;
        }
        running = true;
        try {
            executor.execute(this::drain);
        } catch (RejectedExecutionException ex) {
            fail(GrpcErrors.map(ex));
        }
    }

    private void drain() {
        while (true) {
            Measurement value;
            synchronized (this) {
                if (closed || response.isCancelled()) {
                    close();
                    return;
                }
                if (overflow) {
                    fail(Status.RESOURCE_EXHAUSTED.withDescription("Messwertpuffer voll.").asRuntimeException());
                    return;
                }
                if (pending.isEmpty() || !response.isReady()) {
                    running = false;
                    return;
                }
                value = pending.remove();
            }
            try {
                response.onNext(FloodMapper.measurement(value));
            } catch (RuntimeException ex) {
                fail(GrpcErrors.map(ex));
                return;
            }
        }
    }

    private synchronized void fail(RuntimeException failure) {
        if (!closed) {
            close();
            if (!response.isCancelled()) {
                response.onError(failure);
            }
        }
    }

    private synchronized void close() {
        closed = true;
        pending.clear();
        if (unsubscribe != null) {
            unsubscribe.run();
            unsubscribe = null;
        }
    }
}
