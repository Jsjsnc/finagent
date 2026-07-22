package com.finagent.platform.policy.api;

import com.finagent.platform.policy.model.PolicyStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PolicyVersionRequest(
        @NotBlank @Size(max = 64) String policyCode,
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 64) String category,
        @NotBlank @Size(max = 100000) String contentMarkdown,
        LocalDate effectiveFrom,
        LocalDate expiresOn,
        @Size(max = 500) String changeSummary,
        @NotNull PolicyStatus status) {
}
