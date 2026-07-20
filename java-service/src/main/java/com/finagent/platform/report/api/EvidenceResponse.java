package com.finagent.platform.report.api;

import com.finagent.platform.report.model.AuditReportEvidenceEntity;

public record EvidenceResponse(
        int sequence,
        String evidenceType,
        String sourceRef,
        String title,
        String excerpt) {

    static EvidenceResponse from(AuditReportEvidenceEntity evidence) {
        return new EvidenceResponse(
                evidence.getSequenceNo(),
                evidence.getEvidenceType(),
                evidence.getSourceRef(),
                evidence.getTitle(),
                evidence.getExcerpt());
    }
}
