package com.example.floodmonitor.error;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

import java.time.Instant;

@JacksonXmlRootElement(localName = "apiError")
public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
