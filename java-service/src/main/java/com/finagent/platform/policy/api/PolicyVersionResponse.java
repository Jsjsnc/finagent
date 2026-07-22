package com.finagent.platform.policy.api;

import com.finagent.platform.policy.model.PolicyVersionEntity;
import java.time.Instant;
import java.time.LocalDate;

public record PolicyVersionResponse(
        Long id,
        int versionNumber,
        String contentMarkdown,
        LocalDate effectiveFrom,
        LocalDate expiresOn,
        String changeSummary,
        Long createdBy,
        String createdByName,
        Instant createdAt) {

    public static PolicyVersionResponse from(PolicyVersionEntity entity) {
        return new PolicyVersionResponse(
                entity.getId(),
                entity.getVersionNumber(),
                entity.getContentMarkdown(),
                entity.getEffectiveFrom(),
                entity.getExpiresOn(),
                entity.getChangeSummary(),
                entity.getCreatedBy().getId(),
                entity.getCreatedBy().getDisplayName(),
                entity.getCreatedAt());
    }
}
