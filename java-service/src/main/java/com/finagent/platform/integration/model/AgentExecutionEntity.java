package com.finagent.platform.integration.model;

import com.finagent.platform.audit.model.AuditRiskLevel;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.integration.messaging.AgentExecutionResultEvent;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "agent_executions")
public class AgentExecutionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false, unique = true)
    private AuditTaskEntity task;

    @Column(name = "request_message_id", nullable = false, unique = true, length = 36)
    private String requestMessageId;

    @Column(name = "agent_run_id", length = 36)
    private String agentRunId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AgentExecutionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AgentExecutionStage stage;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 32)
    private AuditRiskLevel riskLevel;

    @Column(name = "audit_passed")
    private Boolean auditPassed;

    @Column(name = "wait_reason", length = 64)
    private String waitReason;

    @Column(name = "error_code", length = 128)
    private String errorCode;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AgentExecutionEntity() {
    }

    private AgentExecutionEntity(
            AuditTaskEntity task,
            String requestMessageId,
            Long requestedBy,
            String correlationId) {
        this.task = task;
        this.requestMessageId = requestMessageId;
        this.requestedBy = requestedBy;
        this.correlationId = correlationId;
        this.status = AgentExecutionStatus.PENDING;
        this.stage = AgentExecutionStage.UPLOADED;
    }

    public static AgentExecutionEntity create(
            AuditTaskEntity task,
            String requestMessageId,
            Long requestedBy,
            String correlationId) {
        return new AgentExecutionEntity(
                task,
                requestMessageId,
                requestedBy,
                correlationId);
    }

    public void markDispatched() {
        if (status == AgentExecutionStatus.PENDING) {
            status = AgentExecutionStatus.DISPATCHED;
        }
    }

    public void applyResult(AgentExecutionResultEvent event) {
        this.agentRunId = event.agentRunId();
        this.status = event.status();
        this.stage = event.stage();
        this.riskLevel = event.riskLevel();
        this.auditPassed = event.auditPassed();
        this.waitReason = event.waitReason();
        this.errorCode = event.error() == null ? null : event.error().code();
        this.errorMessage = event.error() == null ? null : event.error().message();
        if (event.status() == AgentExecutionStatus.COMPLETED
                || event.status() == AgentExecutionStatus.FAILED
                || event.status() == AgentExecutionStatus.CANCELLED) {
            this.completedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public AuditTaskEntity getTask() {
        return task;
    }

    public String getRequestMessageId() {
        return requestMessageId;
    }

    public String getAgentRunId() {
        return agentRunId;
    }

    public AgentExecutionStatus getStatus() {
        return status;
    }

    public AgentExecutionStage getStage() {
        return stage;
    }

    public AuditRiskLevel getRiskLevel() {
        return riskLevel;
    }

    public Boolean getAuditPassed() {
        return auditPassed;
    }

    public String getWaitReason() {
        return waitReason;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public long getVersion() {
        return version;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
