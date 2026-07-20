package com.finagent.platform.audit.api;

import com.finagent.platform.audit.model.AuditActorType;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import java.time.Instant;

public record TaskStateHistoryResponse(
        Long id,
        AuditTaskState fromState,
        AuditTaskState toState,
        String reasonCode,
        String detail,
        AuditActorType actorType,
        String actorId,
        Instant createdAt) {

    public static TaskStateHistoryResponse from(
            TaskStateHistoryEntity entity) {
        return new TaskStateHistoryResponse(
                entity.getId(),
                entity.getFromState(),
                entity.getToState(),
                entity.getReasonCode(),
                entity.getDetail(),
                entity.getActorType(),
                entity.getActorId(),
                entity.getCreatedAt());
    }
}
