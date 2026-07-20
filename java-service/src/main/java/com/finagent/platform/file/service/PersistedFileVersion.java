package com.finagent.platform.file.service;

public record PersistedFileVersion(
        Long fileId,
        Long fileVersionId,
        int versionNumber,
        String originalName,
        String sha256,
        long sizeBytes,
        String contentType) {
}
