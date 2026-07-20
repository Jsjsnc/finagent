package com.finagent.platform.integration.messaging;

import com.finagent.platform.audit.model.AuditRiskLevel;
import java.time.Instant;

public record AgentExecutionResultEvent(
        String schemaVersion,
        String messageId,
        String eventType,
        Instant occurredAt,
        String correlationId,
        String requestMessageId,
        String commandMessageId,
        Long auditTaskId,
        Long organizationId,
        String agentRunId,
        AgentExecutionStatus status,
        AgentExecutionStage stage,
        AuditRiskLevel riskLevel,
        Boolean auditPassed,
        String waitReason,
        AgentExecutionError error,
        AgentExecutionReport report) {

    public static final String SCHEMA_VERSION = "1.0";
    public static final String EVENT_TYPE = "AUDIT_AGENT_RESULT";

    public record AgentExecutionError(
            String code,
            String message,
            boolean retryable) {
    }
}
