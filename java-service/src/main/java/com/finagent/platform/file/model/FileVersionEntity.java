package com.finagent.platform.file.model;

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
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "file_versions")
public class FileVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "file_id", nullable = false)
    private FinancialFileEntity file;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "storage_key", nullable = false, unique = true, length = 512)
    private String storageKey;

    @Column(
            nullable = false,
            length = 64,
            columnDefinition = "char(64)")
    private String sha256;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserEntity createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FileVersionEntity() {
    }

    private FileVersionEntity(
            FinancialFileEntity file,
            int versionNumber,
            String originalName,
            String storageKey,
            String sha256,
            long sizeBytes,
            String contentType,
            UserEntity createdBy) {
        this.file = file;
        this.versionNumber = versionNumber;
        this.originalName = originalName;
        this.storageKey = storageKey;
        this.sha256 = sha256;
        this.sizeBytes = sizeBytes;
        this.contentType = contentType;
        this.createdBy = createdBy;
    }

    public static FileVersionEntity create(
            FinancialFileEntity file,
            int versionNumber,
            String originalName,
            String storageKey,
            String sha256,
            long sizeBytes,
            String contentType,
            UserEntity createdBy) {
        return new FileVersionEntity(
                file,
                versionNumber,
                originalName,
                storageKey,
                sha256,
                sizeBytes,
                contentType,
                createdBy);
    }

    public Long getId() {
        return id;
    }

    public FinancialFileEntity getFile() {
        return file;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getSha256() {
        return sha256;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getContentType() {
        return contentType;
    }

    public UserEntity getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
