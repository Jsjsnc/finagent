package com.finagent.platform.operation.api;

import com.finagent.platform.operation.model.OperationLogEntity;
import java.time.Instant;
import java.util.Map;

public record OperationLogResponse(
        Long id,
        Long userId,
        String username,
        String operationType,
        String resourceType,
        String resourceId,
        String result,
        Map<String, Object> detail,
        String correlationId,
        Instant createdAt) {

    public static OperationLogResponse from(OperationLogEntity entity) {
        return new OperationLogResponse(
                entity.getId(),
                entity.getUser() == null ? null : entity.getUser().getId(),
                entity.getUser() == null
                        ? null
                        : entity.getUser().getUsername(),
                entity.getOperationType(),
                entity.getResourceType(),
                entity.getResourceId(),
                entity.getResult(),
                entity.getDetailJson(),
                entity.getCorrelationId(),
                entity.getCreatedAt());
    }
}
