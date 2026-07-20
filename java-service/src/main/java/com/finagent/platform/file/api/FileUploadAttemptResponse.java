package com.finagent.platform.file.api;

import com.finagent.platform.file.model.FileUploadAttemptEntity;
import java.time.Instant;

public record FileUploadAttemptResponse(
        Long id,
        Long userId,
        Long requestedFileId,
        Long resultFileId,
        Long resultFileVersionId,
        String originalName,
        String contentType,
        long reportedSizeBytes,
        String status,
        String errorCode,
        String errorMessage,
        Instant startedAt,
        Instant completedAt) {

    public static FileUploadAttemptResponse from(
            FileUploadAttemptEntity attempt) {
        return new FileUploadAttemptResponse(
                attempt.getId(),
                attempt.getUserId(),
                attempt.getRequestedFileId(),
                attempt.getResultFileId(),
                attempt.getResultFileVersionId(),
                attempt.getOriginalName(),
                attempt.getContentType(),
                attempt.getReportedSizeBytes(),
                attempt.getStatus().name(),
                attempt.getErrorCode(),
                attempt.getErrorMessage(),
                attempt.getStartedAt(),
                attempt.getCompletedAt());
    }
}
