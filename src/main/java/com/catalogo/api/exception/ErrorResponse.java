package com.catalogo.api.exception;

import java.time.Instant;
import java.util.Map;

/**
 * Consistent shape for every error response returned by the API.
 *
 * @param fieldErrors validation errors keyed by field name; null when the
 *                     error isn't a validation failure.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors) {

    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(Instant.now(), status, error, message, null);
    }

    public static ErrorResponse ofValidation(int status, String error, String message, Map<String, String> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, error, message, fieldErrors);
    }
}
