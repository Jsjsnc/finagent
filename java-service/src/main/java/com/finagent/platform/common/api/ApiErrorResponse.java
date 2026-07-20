package com.finagent.platform.common.api;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors) {

    public ApiErrorResponse {
        fieldErrors = Map.copyOf(fieldErrors);
    }

    public static ApiErrorResponse of(
            int status,
            String code,
            String message,
            String path) {
        return new ApiErrorResponse(
                Instant.now(),
                status,
                code,
                message,
                path,
                Map.of());
    }

    public static ApiErrorResponse validation(
            int status,
            String message,
            String path,
            Map<String, String> fieldErrors) {
        return new ApiErrorResponse(
                Instant.now(),
                status,
                "VALIDATION_FAILED",
                message,
                path,
                fieldErrors);
    }
}
