package com.finagent.platform.report.model;

import com.finagent.platform.integration.messaging.AgentExecutionReport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_report_evidence")
public class AuditReportEvidenceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private AuditReportEntity report;

    @Column(name = "sequence_no", nullable = false)
    private int sequenceNo;

    @Column(name = "evidence_type", nullable = false, length = 32)
    private String evidenceType;

    @Column(name = "source_ref", nullable = false, length = 255)
    private String sourceRef;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, length = 2000)
    private String excerpt;

    protected AuditReportEvidenceEntity() {
    }

    static AuditReportEvidenceEntity create(
            AuditReportEntity report,
            int sequenceNo,
            AgentExecutionReport.Evidence payload) {
        AuditReportEvidenceEntity evidence = new AuditReportEvidenceEntity();
        evidence.report = report;
        evidence.sequenceNo = sequenceNo;
        evidence.evidenceType = payload.evidenceType();
        evidence.sourceRef = payload.sourceRef();
        evidence.title = payload.title();
        evidence.excerpt = payload.excerpt();
        return evidence;
    }

    public int getSequenceNo() { return sequenceNo; }
    public String getEvidenceType() { return evidenceType; }
    public String getSourceRef() { return sourceRef; }
    public String getTitle() { return title; }
    public String getExcerpt() { return excerpt; }
}
