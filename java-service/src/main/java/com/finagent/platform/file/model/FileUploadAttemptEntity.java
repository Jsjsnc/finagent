package com.finagent.platform.file.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "file_upload_attempts")
public class FileUploadAttemptEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "requested_file_id")
    private Long requestedFileId;

    @Column(name = "result_file_id")
    private Long resultFileId;

    @Column(name = "result_file_version_id")
    private Long resultFileVersionId;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    @Column(name = "reported_size_bytes", nullable = false)
    private long reportedSizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FileUploadAttemptStatus status;

    @Column(name = "error_code", length = 128)
    private String errorCode;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected FileUploadAttemptEntity() {
    }

    private FileUploadAttemptEntity(
            Long organizationId,
            Long userId,
            Long requestedFileId,
            String originalName,
            String contentType,
            long reportedSizeBytes) {
        this.organizationId = organizationId;
        this.userId = userId;
        this.requestedFileId = requestedFileId;
        this.originalName = originalName;
        this.contentType = contentType;
        this.reportedSizeBytes = reportedSizeBytes;
        this.status = FileUploadAttemptStatus.STARTED;
    }

    public static FileUploadAttemptEntity start(
            Long organizationId,
            Long userId,
            Long requestedFileId,
            String originalName,
            String contentType,
            long reportedSizeBytes) {
        return new FileUploadAttemptEntity(
                organizationId,
                userId,
                requestedFileId,
                originalName,
                contentType,
                reportedSizeBytes);
    }

    public void succeed(Long fileId, Long fileVersionId) {
        status = FileUploadAttemptStatus.SUCCEEDED;
        resultFileId = fileId;
        resultFileVersionId = fileVersionId;
        errorCode = null;
        errorMessage = null;
        completedAt = Instant.now();
    }

    public void fail(String code, String message) {
        status = FileUploadAttemptStatus.FAILED;
        errorCode = code;
        errorMessage = truncate(message, 1000);
        completedAt = Instant.now();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    public Long getId() {
        return id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getRequestedFileId() {
        return requestedFileId;
    }

    public Long getResultFileId() {
        return resultFileId;
    }

    public Long getResultFileVersionId() {
        return resultFileVersionId;
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getContentType() {
        return contentType;
    }

    public long getReportedSizeBytes() {
        return reportedSizeBytes;
    }

    public FileUploadAttemptStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
