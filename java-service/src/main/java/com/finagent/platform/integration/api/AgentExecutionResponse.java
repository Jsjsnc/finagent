package com.finagent.platform.integration.api;

import com.finagent.platform.audit.model.AuditRiskLevel;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import java.time.Instant;

public record AgentExecutionResponse(
        Long id,
        Long auditTaskId,
        String requestMessageId,
        String agentRunId,
        AgentExecutionStatus status,
        AgentExecutionStage stage,
        AuditRiskLevel riskLevel,
        Boolean auditPassed,
        String waitReason,
        String errorCode,
        String errorMessage,
        String correlationId,
        long version,
        Instant requestedAt,
        Instant updatedAt,
        Instant completedAt) {

    public static AgentExecutionResponse from(AgentExecutionEntity entity) {
        return new AgentExecutionResponse(
                entity.getId(),
                entity.getTask().getId(),
                entity.getRequestMessageId(),
                entity.getAgentRunId(),
                entity.getStatus(),
                entity.getStage(),
                entity.getRiskLevel(),
                entity.getAuditPassed(),
                entity.getWaitReason(),
                entity.getErrorCode(),
                entity.getErrorMessage(),
                entity.getCorrelationId(),
                entity.getVersion(),
                entity.getRequestedAt(),
                entity.getUpdatedAt(),
                entity.getCompletedAt());
    }
}
