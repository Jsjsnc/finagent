package com.finagent.platform.review.api;

import com.finagent.platform.review.model.HumanReviewAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record SubmitHumanReviewRequest(
        @NotNull HumanReviewAction action,
        @Size(max = 1000) String comment,
        @PositiveOrZero long expectedVersion) {
}
