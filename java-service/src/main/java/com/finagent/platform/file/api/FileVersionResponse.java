package com.finagent.platform.file.api;

import com.finagent.platform.file.model.FileVersionEntity;
import java.time.Instant;

public record FileVersionResponse(
        Long id,
        int versionNumber,
        String originalName,
        String sha256,
        long sizeBytes,
        String contentType,
        Long createdBy,
        Instant createdAt,
        String downloadUrl) {

    public static FileVersionResponse from(FileVersionEntity version) {
        Long fileId = version.getFile().getId();
        return new FileVersionResponse(
                version.getId(),
                version.getVersionNumber(),
                version.getOriginalName(),
                version.getSha256(),
                version.getSizeBytes(),
                version.getContentType(),
                version.getCreatedBy().getId(),
                version.getCreatedAt(),
                "/api/v1/files/" + fileId
                        + "/versions/" + version.getVersionNumber()
                        + "/content");
    }
}
