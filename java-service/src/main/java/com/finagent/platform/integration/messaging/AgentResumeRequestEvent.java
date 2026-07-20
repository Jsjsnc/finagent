package com.finagent.platform.integration.messaging;

import java.time.Instant;

public record AgentResumeRequestEvent(
        String schemaVersion,
        String messageId,
        String eventType,
        Instant occurredAt,
        String correlationId,
        String requestMessageId,
        Long auditTaskId,
        Long organizationId,
        String agentRunId,
        String action,
        Long reviewerId,
        String reviewerName,
        String comment) {

    public static final String SCHEMA_VERSION = "1.0";
    public static final String EVENT_TYPE = "AUDIT_AGENT_RESUME_REQUESTED";
}
