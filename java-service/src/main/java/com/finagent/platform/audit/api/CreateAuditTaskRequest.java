package com.finagent.platform.audit.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateAuditTaskRequest(
        @NotNull(message = "文件版本 ID 不能为空")
        @Positive(message = "文件版本 ID 必须为正数")
        Long fileVersionId,

        @NotBlank(message = "任务名称不能为空")
        @Size(max = 255, message = "任务名称不能超过 255 个字符")
        String taskName) {
}
