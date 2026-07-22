package com.finagent.platform.review.api;

import com.finagent.platform.review.model.HumanReviewAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.util.List;

public record SubmitHumanReviewRequest(
        @NotNull HumanReviewAction action,
        @Size(max = 1000) String comment,
        @PositiveOrZero long expectedVersion,
        @Valid List<FindingDecisionRequest> findingDecisions) {

    public SubmitHumanReviewRequest(
            HumanReviewAction action,
            String comment,
            long expectedVersion) {
        this(action, comment, expectedVersion, List.of());
    }

    public record FindingDecisionRequest(
            @NotNull @Size(max = 255) String findingId,
            @NotNull FindingDecision decision,
            @Size(max = 500) String comment) {
    }

    public enum FindingDecision {
        CONFIRMED,
        FALSE_POSITIVE
    }
}
