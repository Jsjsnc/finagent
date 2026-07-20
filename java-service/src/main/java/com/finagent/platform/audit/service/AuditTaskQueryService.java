package com.finagent.platform.audit.service;

import com.finagent.platform.audit.api.AuditTaskDetailResponse;
import com.finagent.platform.audit.api.AuditTaskSummaryResponse;
import com.finagent.platform.audit.api.TaskStateHistoryResponse;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.audit.repository.TaskStateHistoryRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuditTaskQueryService {

    private final AuditTaskRepository auditTaskRepository;
    private final TaskStateHistoryRepository historyRepository;

    public AuditTaskQueryService(
            AuditTaskRepository auditTaskRepository,
            TaskStateHistoryRepository historyRepository) {
        this.auditTaskRepository = auditTaskRepository;
        this.historyRepository = historyRepository;
    }

    public List<AuditTaskSummaryResponse> list(
            AuthenticatedActor actor) {
        return auditTaskRepository
                .findAllByOrganizationIdOrderByCreatedAtDesc(
                        actor.organizationId())
                .stream()
                .map(AuditTaskSummaryResponse::from)
                .toList();
    }

    public AuditTaskDetailResponse get(
            AuthenticatedActor actor,
            Long taskId) {
        AuditTaskEntity task = findTask(actor, taskId);
        List<TaskStateHistoryResponse> history = historyRepository
                .findAllByTaskIdOrderByCreatedAtAscIdAsc(taskId)
                .stream()
                .map(TaskStateHistoryResponse::from)
                .toList();
        return new AuditTaskDetailResponse(
                AuditTaskSummaryResponse.from(task),
                history);
    }

    private AuditTaskEntity findTask(
            AuthenticatedActor actor,
            Long taskId) {
        return auditTaskRepository
                .findByIdAndOrganizationId(taskId, actor.organizationId())
                .orElseThrow(() -> new AuditTaskException(
                        "AUDIT_TASK_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "审核任务不存在：" + taskId));
    }
}
