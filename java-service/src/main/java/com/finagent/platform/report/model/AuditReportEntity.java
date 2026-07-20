package com.finagent.platform.report.model;

import com.finagent.platform.audit.model.AuditRiskLevel;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.integration.messaging.AgentExecutionReport;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "audit_reports")
public class AuditReportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private AuditTaskEntity task;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "executive_summary", nullable = false, length = 2000)
    private String executiveSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 32)
    private AuditRiskLevel riskLevel;

    @Column(name = "audit_passed", nullable = false)
    private boolean auditPassed;

    @Column(name = "row_count", nullable = false)
    private int rowCount;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "anomaly_count", nullable = false)
    private int anomalyCount;

    @Column(name = "markdown_content", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String markdownContent;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(nullable = false, length = 64)
    private String provider;

    @Column(name = "model_name", nullable = false, length = 128)
    private String modelName;

    @Column(name = "agent_run_id", nullable = false, length = 36)
    private String agentRunId;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sequenceNo ASC")
    private List<AuditReportEvidenceEntity> evidence = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditReportEntity() {
    }

    public static AuditReportEntity create(
            AuditTaskEntity task,
            int versionNumber,
            String agentRunId,
            AgentExecutionReport payload) {
        AuditReportEntity report = new AuditReportEntity();
        report.task = task;
        report.versionNumber = versionNumber;
        report.title = payload.title();
        report.executiveSummary = payload.executiveSummary();
        report.riskLevel = payload.riskLevel();
        report.auditPassed = payload.auditPassed();
        report.rowCount = payload.rowCount();
        report.totalAmount = payload.totalAmount();
        report.anomalyCount = payload.anomalyCount();
        report.markdownContent = payload.markdown();
        report.contentSha256 = payload.contentSha256();
        report.provider = payload.provider();
        report.modelName = payload.model();
        report.agentRunId = agentRunId;
        List<AgentExecutionReport.Evidence> payloadEvidence =
                payload.evidence() == null ? List.of() : payload.evidence();
        for (int index = 0; index < payloadEvidence.size(); index++) {
            report.evidence.add(AuditReportEvidenceEntity.create(
                    report,
                    index + 1,
                    payloadEvidence.get(index)));
        }
        return report;
    }

    public Long getId() { return id; }
    public AuditTaskEntity getTask() { return task; }
    public int getVersionNumber() { return versionNumber; }
    public String getTitle() { return title; }
    public String getExecutiveSummary() { return executiveSummary; }
    public AuditRiskLevel getRiskLevel() { return riskLevel; }
    public boolean isAuditPassed() { return auditPassed; }
    public int getRowCount() { return rowCount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public int getAnomalyCount() { return anomalyCount; }
    public String getMarkdownContent() { return markdownContent; }
    public String getContentSha256() { return contentSha256; }
    public String getProvider() { return provider; }
    public String getModelName() { return modelName; }
    public String getAgentRunId() { return agentRunId; }
    public List<AuditReportEvidenceEntity> getEvidence() { return List.copyOf(evidence); }
    public Instant getCreatedAt() { return createdAt; }
}
