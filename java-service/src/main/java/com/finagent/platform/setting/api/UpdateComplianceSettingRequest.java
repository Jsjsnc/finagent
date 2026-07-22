package com.finagent.platform.setting.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateComplianceSettingRequest(
        @NotBlank @Size(max = 2000) String value,
        @PositiveOrZero long expectedVersion) {
}
