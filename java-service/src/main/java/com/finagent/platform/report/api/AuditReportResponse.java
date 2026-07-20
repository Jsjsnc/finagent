package com.finagent.platform.report.api;

import com.finagent.platform.report.model.AuditReportEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AuditReportResponse(
        Long id,
        Long taskId,
        int versionNumber,
        String title,
        String executiveSummary,
        String riskLevel,
        boolean auditPassed,
        int rowCount,
        BigDecimal totalAmount,
        int anomalyCount,
        String markdown,
        String contentSha256,
        String provider,
        String model,
        String agentRunId,
        List<EvidenceResponse> evidence,
        Instant createdAt) {

    public static AuditReportResponse from(AuditReportEntity report) {
        return new AuditReportResponse(
                report.getId(),
                report.getTask().getId(),
                report.getVersionNumber(),
                report.getTitle(),
                report.getExecutiveSummary(),
                report.getRiskLevel().name(),
                report.isAuditPassed(),
                report.getRowCount(),
                report.getTotalAmount(),
                report.getAnomalyCount(),
                report.getMarkdownContent(),
                report.getContentSha256(),
                report.getProvider(),
                report.getModelName(),
                report.getAgentRunId(),
                report.getEvidence().stream().map(EvidenceResponse::from).toList(),
                report.getCreatedAt());
    }
}
