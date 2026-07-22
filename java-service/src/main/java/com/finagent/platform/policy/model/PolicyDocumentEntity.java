package com.finagent.platform.policy.model;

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
@Table(name = "policy_documents")
public class PolicyDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private OrganizationEntity organization;

    @Column(name = "policy_code", nullable = false, length = 64)
    private String policyCode;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, length = 64)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PolicyStatus status;

    @Column(name = "current_version_number", nullable = false)
    private int currentVersionNumber;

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

    protected PolicyDocumentEntity() {
    }

    public static PolicyDocumentEntity create(
            OrganizationEntity organization,
            String policyCode,
            String title,
            String category,
            PolicyStatus status,
            UserEntity createdBy) {
        PolicyDocumentEntity entity = new PolicyDocumentEntity();
        entity.organization = organization;
        entity.policyCode = policyCode;
        entity.title = title;
        entity.category = category;
        entity.status = status;
        entity.currentVersionNumber = 1;
        entity.createdBy = createdBy;
        return entity;
    }

    public int nextVersion(PolicyStatus nextStatus) {
        currentVersionNumber += 1;
        status = nextStatus;
        return currentVersionNumber;
    }

    public void changeStatus(PolicyStatus nextStatus) {
        status = nextStatus;
    }

    public Long getId() { return id; }
    public OrganizationEntity getOrganization() { return organization; }
    public String getPolicyCode() { return policyCode; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public PolicyStatus getStatus() { return status; }
    public int getCurrentVersionNumber() { return currentVersionNumber; }
    public UserEntity getCreatedBy() { return createdBy; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
