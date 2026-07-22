package com.finagent.platform.setting.api;

import com.finagent.platform.setting.model.ComplianceSettingEntity;
import java.time.Instant;

public record ComplianceSettingResponse(
        String key,
        String displayName,
        String value,
        String valueType,
        String description,
        Long updatedBy,
        String updatedByName,
        long version,
        Instant updatedAt) {

    public static ComplianceSettingResponse from(ComplianceSettingEntity entity) {
        return new ComplianceSettingResponse(
                entity.getSettingKey(),
                entity.getDisplayName(),
                entity.getSettingValue(),
                entity.getValueType(),
                entity.getDescription(),
                entity.getUpdatedBy() == null ? null : entity.getUpdatedBy().getId(),
                entity.getUpdatedBy() == null
                        ? null
                        : entity.getUpdatedBy().getDisplayName(),
                entity.getVersion(),
                entity.getUpdatedAt());
    }
}
