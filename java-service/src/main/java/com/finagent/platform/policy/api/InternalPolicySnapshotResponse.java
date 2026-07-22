package com.finagent.platform.policy.api;

import com.finagent.platform.policy.model.PolicyDocumentEntity;
import com.finagent.platform.policy.model.PolicyVersionEntity;
import java.time.LocalDate;

public record InternalPolicySnapshotResponse(
        Long policyId,
        String policyCode,
        String title,
        String category,
        int versionNumber,
        String contentMarkdown,
        LocalDate effectiveFrom,
        LocalDate expiresOn) {

    public static InternalPolicySnapshotResponse from(
            PolicyDocumentEntity document,
            PolicyVersionEntity version) {
        return new InternalPolicySnapshotResponse(
                document.getId(),
                document.getPolicyCode(),
                document.getTitle(),
                document.getCategory(),
                version.getVersionNumber(),
                version.getContentMarkdown(),
                version.getEffectiveFrom(),
                version.getExpiresOn());
    }
}
