package com.finagent.platform.integration.api;

import com.finagent.platform.report.model.AuditReportEntity;
import java.math.BigDecimal;
import java.time.Instant;

public record InternalAuditHistoryResponse(
        Long taskId,
        String taskName,
        String riskLevel,
        String finalState,
        int reportVersion,
        BigDecimal totalAmount,
        int anomalyCount,
        Instant completedAt) {

    public static InternalAuditHistoryResponse from(AuditReportEntity report) {
        return new InternalAuditHistoryResponse(
                report.getTask().getId(),
                report.getTask().getTaskName(),
                report.getRiskLevel() == null ? null : report.getRiskLevel().name(),
                report.getTask().getCurrentState().name(),
                report.getVersionNumber(),
                report.getTotalAmount(),
                report.getAnomalyCount(),
                report.getCreatedAt());
    }
}
