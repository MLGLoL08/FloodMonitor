package com.example.floodmonitor.grpc;

import com.example.floodmonitor.error.ApiException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.RejectedExecutionException;

final class GrpcErrors {
    private static final Logger LOG = LoggerFactory.getLogger(GrpcErrors.class);

    private GrpcErrors() {}

    static StatusRuntimeException map(RuntimeException failure) {
        if (failure instanceof ApiException ex) {
            Status status = switch (ex.kind()) {
                case INVALID_ARGUMENT -> Status.INVALID_ARGUMENT;
                case NOT_FOUND -> Status.NOT_FOUND;
            };
            return status.withDescription(ex.getMessage()).asRuntimeException();
        }
        if (failure instanceof RejectedExecutionException) {
            return Status.UNAVAILABLE.withDescription("Dienst vorübergehend nicht verfügbar.").asRuntimeException();
        }
        LOG.error("Fehler im gRPC-Aufruf", failure);
        return Status.INTERNAL.withDescription("Die Anfrage konnte nicht verarbeitet werden.").asRuntimeException();
    }
}
