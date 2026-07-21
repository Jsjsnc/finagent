package com.finagent.platform.integration.api;

public record AgentToolCallErrorResponse(
        String code,
        String message,
        boolean retryable) {
}
