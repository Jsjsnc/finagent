package com.finagent.platform.audit.model;

import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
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
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "audit_tasks")
public class AuditTaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private OrganizationEntity organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "file_version_id", nullable = false)
    private FileVersionEntity fileVersion;

    @Column(name = "task_name", nullable = false, length = 255)
    private String taskName;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_state", nullable = false, length = 64)
    private AuditTaskState currentState;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 32)
    private AuditRiskLevel riskLevel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserEntity createdBy;

    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AuditTaskEntity() {
    }

    private AuditTaskEntity(
            OrganizationEntity organization,
            FileVersionEntity fileVersion,
            String taskName,
            UserEntity createdBy) {
        this.organization = organization;
        this.fileVersion = fileVersion;
        this.taskName = taskName;
        this.currentState = AuditTaskState.UPLOADED;
        this.createdBy = createdBy;
    }

    public static AuditTaskEntity create(
            OrganizationEntity organization,
            FileVersionEntity fileVersion,
            String taskName,
            UserEntity createdBy) {
        return new AuditTaskEntity(
                organization,
                fileVersion,
                taskName,
                createdBy);
    }

    public void transitionTo(AuditTaskState targetState) {
        this.currentState = targetState;
    }

    public void applyAgentRisk(AuditRiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public Long getId() {
        return id;
    }

    public OrganizationEntity getOrganization() {
        return organization;
    }

    public FileVersionEntity getFileVersion() {
        return fileVersion;
    }

    public String getTaskName() {
        return taskName;
    }

    public AuditTaskState getCurrentState() {
        return currentState;
    }

    public AuditRiskLevel getRiskLevel() {
        return riskLevel;
    }

    public UserEntity getCreatedBy() {
        return createdBy;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
