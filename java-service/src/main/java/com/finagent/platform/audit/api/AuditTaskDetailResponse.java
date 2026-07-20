package com.finagent.platform.audit.api;

import java.util.List;

public record AuditTaskDetailResponse(
        AuditTaskSummaryResponse task,
        List<TaskStateHistoryResponse> stateHistory) {
}
