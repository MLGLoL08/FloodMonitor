package com.example.floodmonitor.error;

public class ApiException extends RuntimeException {
    public enum Kind { INVALID_ARGUMENT, NOT_FOUND }

    private final Kind kind;

    public ApiException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
