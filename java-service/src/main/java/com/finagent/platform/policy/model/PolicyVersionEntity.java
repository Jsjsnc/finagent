package com.finagent.platform.policy.model;

import com.finagent.platform.identity.model.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "policy_versions")
public class PolicyVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_document_id", nullable = false)
    private PolicyDocumentEntity document;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "content_markdown", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String contentMarkdown;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "change_summary", length = 500)
    private String changeSummary;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserEntity createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PolicyVersionEntity() {
    }

    public static PolicyVersionEntity create(
            PolicyDocumentEntity document,
            int versionNumber,
            String contentMarkdown,
            LocalDate effectiveFrom,
            LocalDate expiresOn,
            String changeSummary,
            UserEntity createdBy) {
        PolicyVersionEntity entity = new PolicyVersionEntity();
        entity.document = document;
        entity.versionNumber = versionNumber;
        entity.contentMarkdown = contentMarkdown;
        entity.effectiveFrom = effectiveFrom;
        entity.expiresOn = expiresOn;
        entity.changeSummary = changeSummary;
        entity.createdBy = createdBy;
        return entity;
    }

    public Long getId() { return id; }
    public PolicyDocumentEntity getDocument() { return document; }
    public int getVersionNumber() { return versionNumber; }
    public String getContentMarkdown() { return contentMarkdown; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public LocalDate getExpiresOn() { return expiresOn; }
    public String getChangeSummary() { return changeSummary; }
    public UserEntity getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
