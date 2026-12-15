package com.example.floodmonitor.error;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Clock;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private final Clock clock;

    public ApiExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                              HttpStatusCode status, WebRequest request) {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.add(HttpHeaders.VARY, HttpHeaders.ACCEPT);
        if (status.value() == HttpStatus.NOT_ACCEPTABLE.value()) {
            // No accepted format remains, so use the API's default for the error body.
            responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        }
        HttpStatus httpStatus = HttpStatus.valueOf(status.value());
        String path = ((ServletWebRequest) request).getRequest().getRequestURI();
        ApiError error = new ApiError(clock.instant(), status.value(), httpStatus.getReasonPhrase(),
                message(ex, httpStatus), path);
        return super.handleExceptionInternal(ex, error, responseHeaders, status, request);
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Object> handleApiException(ApiException ex, WebRequest request) {
        HttpStatus status = switch (ex.kind()) {
            case INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        return handleExceptionInternal(ex, null, new HttpHeaders(), status, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        logger.error("Unerwarteter Fehler beim Bearbeiten der Anfrage", ex);
        return handleExceptionInternal(ex, null, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    private String message(Exception ex, HttpStatus status) {
        if (status.is5xxServerError()) {
            return "Die Anfrage konnte nicht verarbeitet werden.";
        }
        if (status == HttpStatus.NOT_ACCEPTABLE) {
            return "Unterstützte Antwortformate sind application/json und application/xml.";
        }
        if (ex instanceof ApiException apiException) {
            return apiException.getMessage();
        }
        if (ex instanceof ErrorResponse errorResponse && errorResponse.getBody().getDetail() != null) {
            return errorResponse.getBody().getDetail();
        }
        return status.getReasonPhrase();
    }
}
