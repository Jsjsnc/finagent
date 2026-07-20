package com.finagent.platform.audit.service;

import com.finagent.platform.audit.api.AuditTaskDetailResponse;
import com.finagent.platform.audit.api.AuditTaskSummaryResponse;
import com.finagent.platform.audit.api.CreateAuditTaskRequest;
import com.finagent.platform.audit.api.TaskStateHistoryResponse;
import com.finagent.platform.audit.api.TransitionAuditTaskRequest;
import com.finagent.platform.audit.model.AuditActorType;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.audit.repository.TaskStateHistoryRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.operation.service.OperationLogService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditTaskCommandService {

    private static final String AUDIT_TASK_RESOURCE = "AUDIT_TASK";

    private final AuditTaskRepository auditTaskRepository;
    private final TaskStateHistoryRepository historyRepository;
    private final FileVersionRepository fileVersionRepository;
    private final UserRepository userRepository;
    private final OperationLogService operationLogService;

    public AuditTaskCommandService(
            AuditTaskRepository auditTaskRepository,
            TaskStateHistoryRepository historyRepository,
            FileVersionRepository fileVersionRepository,
            UserRepository userRepository,
            OperationLogService operationLogService) {
        this.auditTaskRepository = auditTaskRepository;
        this.historyRepository = historyRepository;
        this.fileVersionRepository = fileVersionRepository;
        this.userRepository = userRepository;
        this.operationLogService = operationLogService;
    }

    @Transactional
    public AuditTaskDetailResponse create(
            AuthenticatedActor actor,
            CreateAuditTaskRequest request,
            String requestedCorrelationId) {
        String correlationId = resolveCorrelationId(requestedCorrelationId);
        try {
            FileVersionEntity fileVersion = fileVersionRepository
                    .findById(request.fileVersionId())
                    .filter(version -> version.getFile()
                            .getOrganization()
                            .getId()
                            .equals(actor.organizationId()))
                    .orElseThrow(() -> new AuditTaskException(
                            "FILE_VERSION_NOT_FOUND",
                            HttpStatus.NOT_FOUND,
                            "文件版本不存在：" + request.fileVersionId()));
            UserEntity user = loadActor(actor);
            AuditTaskEntity task = auditTaskRepository.saveAndFlush(
                    AuditTaskEntity.create(
                            fileVersion.getFile().getOrganization(),
                            fileVersion,
                            request.taskName().strip(),
                            user));
            TaskStateHistoryEntity history = historyRepository.saveAndFlush(
                    TaskStateHistoryEntity.create(
                            task,
                            null,
                            AuditTaskState.UPLOADED,
                            "TASK_CREATED",
                            "基于不可变文件版本创建审核任务",
                            AuditActorType.USER,
                            actor.userId().toString()));
            operationLogService.recordSuccess(
                    actor,
                    "AUDIT_TASK_CREATE",
                    AUDIT_TASK_RESOURCE,
                    task.getId().toString(),
                    Map.of(
                            "fileVersionId", fileVersion.getId(),
                            "initialState", AuditTaskState.UPLOADED.name()),
                    correlationId);
            return response(task);
        } catch (AuditTaskException exception) {
            recordFailureSafely(
                    actor,
                    "AUDIT_TASK_CREATE",
                    "FILE_VERSION",
                    request.fileVersionId().toString(),
                    exception,
                    correlationId);
            throw exception;
        }
    }

    @Transactional
    public AuditTaskDetailResponse transition(
            AuthenticatedActor actor,
            Long taskId,
            TransitionAuditTaskRequest request,
            String requestedCorrelationId) {
        String correlationId = resolveCorrelationId(requestedCorrelationId);
        try {
            AuditTaskEntity task = auditTaskRepository
                    .findByIdAndOrganizationId(
                            taskId,
                            actor.organizationId())
                    .orElseThrow(() -> new AuditTaskException(
                            "AUDIT_TASK_NOT_FOUND",
                            HttpStatus.NOT_FOUND,
                            "审核任务不存在：" + taskId));
            if (task.getVersion() != request.expectedVersion()) {
                throw new AuditTaskException(
                        "AUDIT_TASK_VERSION_CONFLICT",
                        HttpStatus.CONFLICT,
                        "审核任务已被其他请求更新，请刷新后重试");
            }

            AuditTaskState fromState = task.getCurrentState();
            AuditTaskStateMachine.requireAllowed(
                    fromState,
                    request.targetState());
            task.transitionTo(request.targetState());
            auditTaskRepository.saveAndFlush(task);

            TaskStateHistoryEntity history = historyRepository.saveAndFlush(
                    TaskStateHistoryEntity.create(
                            task,
                            fromState,
                            request.targetState(),
                            request.reasonCode(),
                            normalizedDetail(request.detail()),
                            AuditActorType.USER,
                            actor.userId().toString()));
            operationLogService.recordSuccess(
                    actor,
                    "AUDIT_TASK_TRANSITION",
                    AUDIT_TASK_RESOURCE,
                    taskId.toString(),
                    Map.of(
                            "fromState", fromState.name(),
                            "toState", request.targetState().name(),
                            "reasonCode", request.reasonCode(),
                            "taskVersion", task.getVersion()),
                    correlationId);
            return response(task);
        } catch (AuditTaskException exception) {
            recordFailureSafely(
                    actor,
                    "AUDIT_TASK_TRANSITION",
                    AUDIT_TASK_RESOURCE,
                    taskId.toString(),
                    exception,
                    correlationId);
            throw exception;
        }
    }

    private UserEntity loadActor(AuthenticatedActor actor) {
        UserEntity user = userRepository.findById(actor.userId())
                .orElseThrow(() -> unauthorizedActor());
        if (!user.getOrganization().getId().equals(actor.organizationId())) {
            throw unauthorizedActor();
        }
        return user;
    }

    private AuditTaskException unauthorizedActor() {
        return new AuditTaskException(
                "AUTHENTICATED_USER_NOT_FOUND",
                HttpStatus.UNAUTHORIZED,
                "当前登录用户不存在或组织信息不一致");
    }

    private AuditTaskDetailResponse response(AuditTaskEntity task) {
        List<TaskStateHistoryResponse> history = historyRepository
                .findAllByTaskIdOrderByCreatedAtAscIdAsc(task.getId())
                .stream()
                .map(TaskStateHistoryResponse::from)
                .toList();
        return new AuditTaskDetailResponse(
                AuditTaskSummaryResponse.from(task),
                history);
    }

    private String normalizedDetail(String detail) {
        if (detail == null || detail.isBlank()) {
            return null;
        }
        return detail.strip();
    }

    private String resolveCorrelationId(String requestedCorrelationId) {
        if (requestedCorrelationId == null
                || requestedCorrelationId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        String correlationId = requestedCorrelationId.strip();
        if (correlationId.length() > 128) {
            throw new AuditTaskException(
                    "INVALID_CORRELATION_ID",
                    HttpStatus.BAD_REQUEST,
                    "X-Correlation-ID 不能超过 128 个字符");
        }
        return correlationId;
    }

    private void recordFailureSafely(
            AuthenticatedActor actor,
            String operationType,
            String resourceType,
            String resourceId,
            AuditTaskException exception,
            String correlationId) {
        try {
            operationLogService.recordFailure(
                    actor,
                    operationType,
                    resourceType,
                    resourceId,
                    Map.of(
                            "errorCode", exception.getCode(),
                            "message", exception.getMessage()),
                    correlationId);
        } catch (RuntimeException logException) {
            exception.addSuppressed(logException);
        }
    }
}
