package com.finagent.platform.integration.service;

import org.springframework.http.HttpStatus;

public class IntegrationException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public IntegrationException(
            String code,
            HttpStatus status,
            String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
