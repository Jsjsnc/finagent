package com.finagent.platform.file.api;

import com.finagent.platform.file.model.FinancialFileEntity;
import java.time.Instant;

public record FileSummaryResponse(
        Long id,
        String originalName,
        String status,
        int latestVersion,
        Long ownerUserId,
        Instant createdAt,
        Instant updatedAt) {

    public static FileSummaryResponse from(FinancialFileEntity file) {
        return new FileSummaryResponse(
                file.getId(),
                file.getOriginalName(),
                file.getStatus().name(),
                file.getLatestVersion(),
                file.getOwner().getId(),
                file.getCreatedAt(),
                file.getUpdatedAt());
    }
}
