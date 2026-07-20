package com.finagent.platform.review.api;

import com.finagent.platform.review.model.HumanReviewEntity;
import java.time.Instant;

public record HumanReviewResponse(
        Long id,
        Long taskId,
        String commandMessageId,
        String action,
        String comment,
        Long reviewerId,
        String reviewerName,
        String correlationId,
        Instant createdAt) {

    public static HumanReviewResponse from(HumanReviewEntity review) {
        return new HumanReviewResponse(
                review.getId(),
                review.getTask().getId(),
                review.getCommandMessageId(),
                review.getAction().name(),
                review.getComment(),
                review.getReviewer().getId(),
                review.getReviewer().getDisplayName(),
                review.getCorrelationId(),
                review.getCreatedAt());
    }
}
