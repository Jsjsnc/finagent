package com.finagent.platform.integration.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.integration.api.AgentExecutionResponse;
import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.messaging.AgentExecutionRequestEvent;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import com.finagent.platform.operation.service.OperationLogService;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgentExecutionDispatchService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE =
            new TypeReference<>() {
            };

    private final AuditTaskRepository auditTaskRepository;
    private final AgentExecutionRepository executionRepository;
    private final OutboxMessageRepository outboxRepository;
    private final OperationLogService operationLogService;
    private final IntegrationProperties properties;
    private final ObjectMapper objectMapper;

    public AgentExecutionDispatchService(
            AuditTaskRepository auditTaskRepository,
            AgentExecutionRepository executionRepository,
            OutboxMessageRepository outboxRepository,
            OperationLogService operationLogService,
            IntegrationProperties properties,
            ObjectMapper objectMapper) {
        this.auditTaskRepository = auditTaskRepository;
        this.executionRepository = executionRepository;
        this.outboxRepository = outboxRepository;
        this.operationLogService = operationLogService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AgentExecutionResponse dispatch(
            AuthenticatedActor actor,
            Long taskId,
            String requestedCorrelationId) {
        AuditTaskEntity task = loadTask(actor, taskId);
        AgentExecutionEntity existing = executionRepository
                .findByTaskId(taskId)
                .orElse(null);
        if (existing != null) {
            return AgentExecutionResponse.from(existing);
        }
        if (task.getCurrentState() != AuditTaskState.UPLOADED) {
            throw new IntegrationException(
                    "AUDIT_TASK_NOT_DISPATCHABLE",
                    HttpStatus.CONFLICT,
                    "只有 UPLOADED 状态的审核任务可以发起 Agent 执行");
        }

        String correlationId = resolveCorrelationId(requestedCorrelationId);
        String messageId = UUID.randomUUID().toString();
        FileVersionEntity version = task.getFileVersion();
        AgentExecutionRequestEvent event = new AgentExecutionRequestEvent(
                AgentExecutionRequestEvent.SCHEMA_VERSION,
                messageId,
                AgentExecutionRequestEvent.EVENT_TYPE,
                Instant.now(),
                correlationId,
                task.getId(),
                version.getId(),
                task.getOrganization().getId(),
                actor.userId(),
                version.getOriginalName(),
                version.getSha256());
        AgentExecutionEntity execution = executionRepository.saveAndFlush(
                AgentExecutionEntity.create(
                        task,
                        messageId,
                        actor.userId(),
                        correlationId));
        outboxRepository.save(OutboxMessageEntity.create(
                messageId,
                "AUDIT_TASK",
                taskId.toString(),
                AgentExecutionRequestEvent.EVENT_TYPE,
                properties.requestRoutingKey(),
                objectMapper.convertValue(event, MAP_TYPE)));
        operationLogService.recordSuccess(
                actor,
                "AGENT_EXECUTION_DISPATCH",
                "AUDIT_TASK",
                taskId.toString(),
                Map.of(
                        "requestMessageId", messageId,
                        "fileVersionId", version.getId()),
                correlationId);
        return AgentExecutionResponse.from(execution);
    }

    @Transactional(readOnly = true)
    public AgentExecutionResponse get(
            AuthenticatedActor actor,
            Long taskId) {
        loadTask(actor, taskId);
        return executionRepository.findByTaskId(taskId)
                .map(AgentExecutionResponse::from)
                .orElseThrow(() -> new IntegrationException(
                        "AGENT_EXECUTION_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "审核任务尚未发起 Agent 执行：" + taskId));
    }

    private AuditTaskEntity loadTask(
            AuthenticatedActor actor,
            Long taskId) {
        return auditTaskRepository.findByIdAndOrganizationId(
                        taskId,
                        actor.organizationId())
                .orElseThrow(() -> new IntegrationException(
                        "AUDIT_TASK_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "审核任务不存在：" + taskId));
    }

    private String resolveCorrelationId(String requested) {
        if (requested == null || requested.isBlank()) {
            return UUID.randomUUID().toString();
        }
        String value = requested.strip();
        if (value.length() > 128) {
            throw new IntegrationException(
                    "INVALID_CORRELATION_ID",
                    HttpStatus.BAD_REQUEST,
                    "X-Correlation-ID 不能超过 128 个字符");
        }
        return value;
    }
}
