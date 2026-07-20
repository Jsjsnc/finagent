package com.finagent.platform.file.service;

public record UploadFileMetadata(
        String originalName,
        String extension,
        String contentType,
        long reportedSizeBytes) {
}
