package com.finagent.platform.review.model;

import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.identity.model.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "human_reviews")
public class HumanReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false, unique = true)
    private AuditTaskEntity task;

    @Column(name = "command_message_id", nullable = false, unique = true, length = 36)
    private String commandMessageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private HumanReviewAction action;

    @Column(length = 1000)
    private String comment;

    @Column(name = "finding_decisions_json", columnDefinition = "MEDIUMTEXT")
    private String findingDecisionsJson;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private UserEntity reviewer;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected HumanReviewEntity() {
    }

    public static HumanReviewEntity create(
            AuditTaskEntity task,
            String commandMessageId,
            HumanReviewAction action,
            String comment,
            String findingDecisionsJson,
            UserEntity reviewer,
            String correlationId) {
        HumanReviewEntity review = new HumanReviewEntity();
        review.task = task;
        review.commandMessageId = commandMessageId;
        review.action = action;
        review.comment = comment;
        review.findingDecisionsJson = findingDecisionsJson;
        review.reviewer = reviewer;
        review.correlationId = correlationId;
        return review;
    }

    public static HumanReviewEntity create(
            AuditTaskEntity task,
            String commandMessageId,
            HumanReviewAction action,
            String comment,
            UserEntity reviewer,
            String correlationId) {
        return create(
                task,
                commandMessageId,
                action,
                comment,
                "[]",
                reviewer,
                correlationId);
    }

    public Long getId() { return id; }
    public AuditTaskEntity getTask() { return task; }
    public String getCommandMessageId() { return commandMessageId; }
    public HumanReviewAction getAction() { return action; }
    public String getComment() { return comment; }
    public String getFindingDecisionsJson() { return findingDecisionsJson; }
    public UserEntity getReviewer() { return reviewer; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
}
