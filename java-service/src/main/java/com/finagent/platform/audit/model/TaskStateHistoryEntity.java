package com.finagent.platform.audit.model;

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
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "task_state_history")
public class TaskStateHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private AuditTaskEntity task;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_state", length = 64)
    private AuditTaskState fromState;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_state", nullable = false, length = 64)
    private AuditTaskState toState;

    @Column(name = "reason_code", nullable = false, length = 128)
    private String reasonCode;

    @Column(length = 1000)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 32)
    private AuditActorType actorType;

    @Column(name = "actor_id", nullable = false, length = 128)
    private String actorId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TaskStateHistoryEntity() {
    }

    private TaskStateHistoryEntity(
            AuditTaskEntity task,
            AuditTaskState fromState,
            AuditTaskState toState,
            String reasonCode,
            String detail,
            AuditActorType actorType,
            String actorId) {
        this.task = task;
        this.fromState = fromState;
        this.toState = toState;
        this.reasonCode = reasonCode;
        this.detail = detail;
        this.actorType = actorType;
        this.actorId = actorId;
    }

    public static TaskStateHistoryEntity create(
            AuditTaskEntity task,
            AuditTaskState fromState,
            AuditTaskState toState,
            String reasonCode,
            String detail,
            AuditActorType actorType,
            String actorId) {
        return new TaskStateHistoryEntity(
                task,
                fromState,
                toState,
                reasonCode,
                detail,
                actorType,
                actorId);
    }

    public Long getId() {
        return id;
    }

    public AuditTaskEntity getTask() {
        return task;
    }

    public AuditTaskState getFromState() {
        return fromState;
    }

    public AuditTaskState getToState() {
        return toState;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public String getDetail() {
        return detail;
    }

    public AuditActorType getActorType() {
        return actorType;
    }

    public String getActorId() {
        return actorId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
