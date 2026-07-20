package com.finagent.platform.audit.api;

import com.finagent.platform.audit.model.AuditTaskState;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record TransitionAuditTaskRequest(
        @NotNull(message = "目标状态不能为空")
        AuditTaskState targetState,

        @NotNull(message = "预期版本号不能为空")
        @PositiveOrZero(message = "预期版本号不能为负数")
        Long expectedVersion,

        @NotBlank(message = "状态变更原因不能为空")
        @Pattern(
                regexp = "[A-Z][A-Z0-9_]{2,127}",
                message = "状态变更原因必须是 3-128 位大写编码")
        String reasonCode,

        @Size(max = 1000, message = "状态变更说明不能超过 1000 个字符")
        String detail) {
}
