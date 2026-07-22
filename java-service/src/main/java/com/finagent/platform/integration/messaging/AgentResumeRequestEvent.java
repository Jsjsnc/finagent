package com.finagent.platform.integration.messaging;

import java.time.Instant;
import java.util.List;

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
        String comment,
        List<FindingDecision> findingDecisions) {

    public AgentResumeRequestEvent(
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
        this(
                schemaVersion,
                messageId,
                eventType,
                occurredAt,
                correlationId,
                requestMessageId,
                auditTaskId,
                organizationId,
                agentRunId,
                action,
                reviewerId,
                reviewerName,
                comment,
                List.of());
    }

    public record FindingDecision(
            String findingId,
            String decision,
            String comment) {
    }

    public static final String SCHEMA_VERSION = "1.0";
    public static final String EVENT_TYPE = "AUDIT_AGENT_RESUME_REQUESTED";
}
