package com.finagent.platform.review.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.messaging.AgentResumeRequestEvent;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.review.api.HumanReviewResponse;
import com.finagent.platform.review.api.SubmitHumanReviewRequest;
import com.finagent.platform.review.model.HumanReviewEntity;
import com.finagent.platform.review.repository.HumanReviewRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HumanReviewService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE =
            new TypeReference<>() { };

    private final AuditTaskRepository taskRepository;
    private final AgentExecutionRepository executionRepository;
    private final HumanReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final OutboxMessageRepository outboxRepository;
    private final OperationLogService operationLogService;
    private final IntegrationProperties properties;
    private final ObjectMapper objectMapper;

    public HumanReviewService(
            AuditTaskRepository taskRepository,
            AgentExecutionRepository executionRepository,
            HumanReviewRepository reviewRepository,
            UserRepository userRepository,
            OutboxMessageRepository outboxRepository,
            OperationLogService operationLogService,
            IntegrationProperties properties,
            ObjectMapper objectMapper) {
        this.taskRepository = taskRepository;
        this.executionRepository = executionRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.outboxRepository = outboxRepository;
        this.operationLogService = operationLogService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public HumanReviewResponse submit(
            AuthenticatedActor actor,
            Long taskId,
            SubmitHumanReviewRequest request,
            String requestedCorrelationId) {
        AuditTaskEntity task = taskRepository
                .findByIdAndOrganizationId(taskId, actor.organizationId())
                .orElseThrow(() -> notFound("审核任务不存在：" + taskId));
        HumanReviewEntity existing = reviewRepository.findByTaskId(taskId).orElse(null);
        if (existing != null) {
            if (existing.getAction() == request.action()
                    && existing.getReviewer().getId().equals(actor.userId())) {
                return HumanReviewResponse.from(existing);
            }
            throw conflict("该任务已经提交过人工复核决定");
        }
        if (task.getCurrentState() != AuditTaskState.WAITING_FOR_HUMAN) {
            throw conflict("只有 WAITING_FOR_HUMAN 状态的任务可以人工复核");
        }
        if (task.getVersion() != request.expectedVersion()) {
            throw conflict("审核任务版本已变化，请刷新后重试");
        }
        AgentExecutionEntity execution = executionRepository.findByTaskId(taskId)
                .orElseThrow(() -> notFound("Agent 执行记录不存在：" + taskId));
        if (execution.getStatus() != AgentExecutionStatus.WAITING_FOR_HUMAN
                || !("HIGH_RISK_REVIEW".equals(execution.getWaitReason())
                        || "COMPLIANCE_REVIEW_REQUIRED".equals(
                                execution.getWaitReason()))
                || execution.getAgentRunId() == null) {
            throw conflict("当前 Agent 执行不处于费用合规人工复核节点");
        }
        UserEntity reviewer = userRepository.findById(actor.userId())
                .filter(user -> user.getOrganization().getId().equals(actor.organizationId()))
                .orElseThrow(() -> notFound("复核用户不存在"));

        String correlationId = correlationId(requestedCorrelationId);
        String commandMessageId = UUID.randomUUID().toString();
        String comment = normalize(request.comment());
        List<AgentResumeRequestEvent.FindingDecision> findingDecisions =
                request.findingDecisions() == null
                        ? List.of()
                        : request.findingDecisions().stream()
                                .map(item -> new AgentResumeRequestEvent.FindingDecision(
                                        item.findingId(),
                                        item.decision().name(),
                                        normalize(item.comment())))
                                .toList();
        String findingDecisionsJson;
        try {
            findingDecisionsJson = objectMapper.writeValueAsString(findingDecisions);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalStateException("无法序列化人工异常判定", exception);
        }
        AgentResumeRequestEvent event = new AgentResumeRequestEvent(
                AgentResumeRequestEvent.SCHEMA_VERSION,
                commandMessageId,
                AgentResumeRequestEvent.EVENT_TYPE,
                Instant.now(),
                correlationId,
                execution.getRequestMessageId(),
                taskId,
                actor.organizationId(),
                execution.getAgentRunId(),
                request.action().name(),
                actor.userId(),
                reviewer.getDisplayName(),
                comment,
                findingDecisions);
        HumanReviewEntity review = reviewRepository.saveAndFlush(HumanReviewEntity.create(
                task,
                commandMessageId,
                request.action(),
                comment,
                findingDecisionsJson,
                reviewer,
                correlationId));
        outboxRepository.save(OutboxMessageEntity.create(
                commandMessageId,
                "AUDIT_TASK",
                taskId.toString(),
                AgentResumeRequestEvent.EVENT_TYPE,
                properties.requestRoutingKey(),
                objectMapper.convertValue(event, MAP_TYPE)));
        operationLogService.recordSuccess(
                actor,
                "HUMAN_REVIEW_SUBMIT",
                "AUDIT_TASK",
                taskId.toString(),
                Map.of(
                        "action", request.action().name(),
                        "commandMessageId", commandMessageId),
                correlationId);
        return HumanReviewResponse.from(review);
    }

    private String correlationId(String requested) {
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

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private IntegrationException notFound(String message) {
        return new IntegrationException("HUMAN_REVIEW_NOT_FOUND", HttpStatus.NOT_FOUND, message);
    }

    private IntegrationException conflict(String message) {
        return new IntegrationException("HUMAN_REVIEW_CONFLICT", HttpStatus.CONFLICT, message);
    }
}
