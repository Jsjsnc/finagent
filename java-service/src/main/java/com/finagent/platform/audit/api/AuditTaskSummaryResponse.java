package com.finagent.platform.audit.api;

import com.finagent.platform.audit.model.AuditRiskLevel;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.file.model.FileVersionEntity;
import java.time.Instant;

public record AuditTaskSummaryResponse(
        Long id,
        String taskName,
        Long fileId,
        Long fileVersionId,
        int fileVersionNumber,
        String originalFileName,
        AuditTaskState currentState,
        AuditRiskLevel riskLevel,
        long version,
        Long createdBy,
        String createdByName,
        Instant createdAt,
        Instant updatedAt) {

    public static AuditTaskSummaryResponse from(AuditTaskEntity entity) {
        FileVersionEntity fileVersion = entity.getFileVersion();
        return new AuditTaskSummaryResponse(
                entity.getId(),
                entity.getTaskName(),
                fileVersion.getFile().getId(),
                fileVersion.getId(),
                fileVersion.getVersionNumber(),
                fileVersion.getOriginalName(),
                entity.getCurrentState(),
                entity.getRiskLevel(),
                entity.getVersion(),
                entity.getCreatedBy().getId(),
                entity.getCreatedBy().getDisplayName(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
