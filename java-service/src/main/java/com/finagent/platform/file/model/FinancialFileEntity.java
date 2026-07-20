package com.finagent.platform.file.model;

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
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "financial_files")
public class FinancialFileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private OrganizationEntity organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private UserEntity owner;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FinancialFileStatus status;

    @Column(name = "latest_version", nullable = false)
    private int latestVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FinancialFileEntity() {
    }

    private FinancialFileEntity(
            OrganizationEntity organization,
            UserEntity owner,
            String originalName) {
        this.organization = organization;
        this.owner = owner;
        this.originalName = originalName;
        this.status = FinancialFileStatus.ACTIVE;
        this.latestVersion = 1;
    }

    public static FinancialFileEntity create(
            OrganizationEntity organization,
            UserEntity owner,
            String originalName) {
        return new FinancialFileEntity(organization, owner, originalName);
    }

    public int allocateNextVersion() {
        latestVersion += 1;
        return latestVersion;
    }

    public Long getId() {
        return id;
    }

    public OrganizationEntity getOrganization() {
        return organization;
    }

    public UserEntity getOwner() {
        return owner;
    }

    public String getOriginalName() {
        return originalName;
    }

    public FinancialFileStatus getStatus() {
        return status;
    }

    public int getLatestVersion() {
        return latestVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
