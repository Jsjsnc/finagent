package com.finagent.platform.integration.messaging;

import java.time.Instant;

public record AgentExecutionRequestEvent(
        String schemaVersion,
        String messageId,
        String eventType,
        Instant occurredAt,
        String correlationId,
        Long auditTaskId,
        Long fileVersionId,
        Long organizationId,
        Long requestedBy,
        String originalFileName,
        String fileSha256) {

    public static final String SCHEMA_VERSION = "1.0";
    public static final String EVENT_TYPE = "AUDIT_AGENT_REQUESTED";
}
