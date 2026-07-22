package com.finagent.platform.policy.api;

import com.finagent.platform.policy.model.PolicyDocumentEntity;
import java.time.Instant;
import java.util.List;

public record PolicyDocumentResponse(
        Long id,
        String policyCode,
        String title,
        String category,
        String status,
        int currentVersionNumber,
        long version,
        Instant createdAt,
        Instant updatedAt,
        List<PolicyVersionResponse> versions) {

    public static PolicyDocumentResponse from(
            PolicyDocumentEntity document,
            List<PolicyVersionEntityView> versions) {
        return new PolicyDocumentResponse(
                document.getId(),
                document.getPolicyCode(),
                document.getTitle(),
                document.getCategory(),
                document.getStatus().name(),
                document.getCurrentVersionNumber(),
                document.getVersion(),
                document.getCreatedAt(),
                document.getUpdatedAt(),
                versions.stream().map(PolicyVersionEntityView::response).toList());
    }

    public record PolicyVersionEntityView(PolicyVersionResponse response) {
    }
}
