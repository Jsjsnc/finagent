package com.finagent.platform.file.api;

public record FileUploadResponse(
        Long uploadAttemptId,
        Long fileId,
        Long fileVersionId,
        int versionNumber,
        String originalName,
        String sha256,
        long sizeBytes,
        String contentType) {
}
