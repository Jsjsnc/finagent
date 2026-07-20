package com.finagent.platform.integration.messaging;

import com.finagent.platform.audit.model.AuditRiskLevel;
import java.math.BigDecimal;
import java.util.List;

public record AgentExecutionReport(
        String title,
        String executiveSummary,
        AuditRiskLevel riskLevel,
        boolean auditPassed,
        int rowCount,
        BigDecimal totalAmount,
        int anomalyCount,
        String markdown,
        String contentSha256,
        List<Evidence> evidence,
        String provider,
        String model) {

    public record Evidence(
            String evidenceType,
            String sourceRef,
            String title,
            String excerpt) {
    }
}
