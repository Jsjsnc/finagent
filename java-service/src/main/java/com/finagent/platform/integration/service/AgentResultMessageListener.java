package com.finagent.platform.integration.service;

import com.finagent.platform.audit.model.AuditActorType;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.audit.repository.TaskStateHistoryRepository;
import com.finagent.platform.audit.service.AuditTaskStateMachine;
import com.finagent.platform.integration.messaging.AgentExecutionResultEvent;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.InboxMessageEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.InboxMessageRepository;
import com.finagent.platform.report.model.AuditReportEntity;
import com.finagent.platform.report.repository.AuditReportRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AgentResultMessageListener {

    private static final List<AuditTaskState> PROGRESS_STATES = List.of(
            AuditTaskState.PARSED,
            AuditTaskState.VALIDATED,
            AuditTaskState.ANALYZED,
            AuditTaskState.POLICY_CHECKED,
            AuditTaskState.REPORT_GENERATED);

    private final InboxMessageRepository inboxRepository;
    private final AgentExecutionRepository executionRepository;
    private final AuditTaskRepository taskRepository;
    private final TaskStateHistoryRepository historyRepository;
    private final AuditReportRepository reportRepository;

    public AgentResultMessageListener(
            InboxMessageRepository inboxRepository,
            AgentExecutionRepository executionRepository,
            AuditTaskRepository taskRepository,
            TaskStateHistoryRepository historyRepository,
            AuditReportRepository reportRepository) {
        this.inboxRepository = inboxRepository;
        this.executionRepository = executionRepository;
        this.taskRepository = taskRepository;
        this.historyRepository = historyRepository;
        this.reportRepository = reportRepository;
    }

    @RabbitListener(queues = "${finagent.integration.result-queue}")
    @Transactional
    public void handle(AgentExecutionResultEvent event) {
        validateEnvelope(event);
        if (inboxRepository.existsById(event.messageId())) {
            return;
        }

        AgentExecutionEntity execution = executionRepository
                .findByRequestMessageId(event.requestMessageId())
                .orElseThrow(() -> reject(
                        "Unknown request message: "
                                + event.requestMessageId()));
        AuditTaskEntity task = execution.getTask();
        if (!task.getId().equals(event.auditTaskId())
                || !task.getOrganization().getId()
                        .equals(event.organizationId())) {
            throw reject("Result message does not match its audit task");
        }

        String previousWaitReason = execution.getWaitReason();
        execution.applyResult(event);
        task.applyAgentRisk(event.riskLevel());
        persistReport(task, event);
        List<TaskStateHistoryEntity> histories = new ArrayList<>();
        advanceProgress(task, event, previousWaitReason, histories);
        applyTerminalOrWaitState(task, event, histories);

        taskRepository.save(task);
        historyRepository.saveAll(histories);
        inboxRepository.save(InboxMessageEntity.create(
                event.messageId(),
                event.eventType()));
    }

    private void advanceProgress(
            AuditTaskEntity task,
            AgentExecutionResultEvent event,
            String previousWaitReason,
            List<TaskStateHistoryEntity> histories) {
        AuditTaskState target = progressTarget(event);
        if (target == AuditTaskState.UPLOADED) {
            return;
        }
        int targetIndex = PROGRESS_STATES.indexOf(target);
        int startIndex = progressStartIndex(task, event, previousWaitReason);
        for (int index = startIndex; index <= targetIndex; index++) {
            AuditTaskState step = PROGRESS_STATES.get(index);
            if (task.getCurrentState() == step) {
                continue;
            }
            transition(
                    task,
                    step,
                    "AGENT_STAGE_" + step.name(),
                    "Agent 已完成 " + step.name() + " 阶段",
                    event.agentRunId(),
                    histories);
        }
    }

    private int progressStartIndex(
            AuditTaskEntity task,
            AgentExecutionResultEvent event,
            String previousWaitReason) {
        if (task.getCurrentState() == AuditTaskState.WAITING_FOR_HUMAN) {
            if (event.status() == AgentExecutionStatus.CANCELLED
                    || event.status() == AgentExecutionStatus.FAILED) {
                return PROGRESS_STATES.size();
            }
            return "DATA_CORRECTION_REQUIRED".equals(previousWaitReason)
                    ? PROGRESS_STATES.indexOf(AuditTaskState.VALIDATED)
                    : PROGRESS_STATES.indexOf(AuditTaskState.POLICY_CHECKED);
        }
        int currentIndex = PROGRESS_STATES.indexOf(task.getCurrentState());
        return currentIndex < 0 ? 0 : currentIndex + 1;
    }

    private AuditTaskState progressTarget(
            AgentExecutionResultEvent event) {
        if (event.stage() == AgentExecutionStage.REPORT_GENERATED) {
            return AuditTaskState.REPORT_GENERATED;
        }
        if (event.stage() == AgentExecutionStage.POLICY_CHECKED) {
            return AuditTaskState.POLICY_CHECKED;
        }
        if (event.stage() == AgentExecutionStage.ANALYZED) {
            return AuditTaskState.ANALYZED;
        }
        if (event.stage() == AgentExecutionStage.VALIDATED) {
            if (event.status() == AgentExecutionStatus.WAITING_FOR_HUMAN
                    && "DATA_CORRECTION_REQUIRED".equals(
                            event.waitReason())) {
                return AuditTaskState.PARSED;
            }
            return AuditTaskState.VALIDATED;
        }
        if (event.stage() == AgentExecutionStage.PARSED) {
            return AuditTaskState.PARSED;
        }
        return AuditTaskState.UPLOADED;
    }

    private void applyTerminalOrWaitState(
            AuditTaskEntity task,
            AgentExecutionResultEvent event,
            List<TaskStateHistoryEntity> histories) {
        AuditTaskState target = switch (event.status()) {
            case COMPLETED -> AuditTaskState.COMPLETED;
            case WAITING_FOR_HUMAN -> AuditTaskState.WAITING_FOR_HUMAN;
            case FAILED -> AuditTaskState.FAILED;
            case CANCELLED -> AuditTaskState.CANCELLED;
            default -> null;
        };
        if (target == null || task.getCurrentState() == target) {
            return;
        }
        String detail = event.error() == null
                ? event.waitReason()
                : event.error().code() + ": " + event.error().message();
        transition(
                task,
                target,
                "AGENT_RESULT_" + event.status().name(),
                detail,
                event.agentRunId(),
                histories);
    }

    private void persistReport(
            AuditTaskEntity task,
            AgentExecutionResultEvent event) {
        if (event.report() == null) {
            return;
        }
        String actualSha256 = sha256(event.report().markdown());
        if (!actualSha256.equals(event.report().contentSha256())) {
            throw reject("Agent report SHA-256 does not match its content");
        }
        int nextVersion = reportRepository.findMaxVersionByTaskId(task.getId()) + 1;
        reportRepository.save(AuditReportEntity.create(
                task,
                nextVersion,
                event.agentRunId(),
                event.report()));
    }

    private String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(
                    digest.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void transition(
            AuditTaskEntity task,
            AuditTaskState target,
            String reasonCode,
            String detail,
            String agentRunId,
            List<TaskStateHistoryEntity> histories) {
        AuditTaskState from = task.getCurrentState();
        AuditTaskStateMachine.requireAllowed(from, target);
        task.transitionTo(target);
        histories.add(TaskStateHistoryEntity.create(
                task,
                from,
                target,
                reasonCode,
                detail,
                AuditActorType.AGENT,
                agentRunId == null ? "python-agent" : agentRunId));
    }

    private void validateEnvelope(AgentExecutionResultEvent event) {
        if (!AgentExecutionResultEvent.SCHEMA_VERSION.equals(
                        event.schemaVersion())
                || !AgentExecutionResultEvent.EVENT_TYPE.equals(
                        event.eventType())
                || event.messageId() == null
                || event.requestMessageId() == null
                || event.commandMessageId() == null
                || event.auditTaskId() == null
                || event.organizationId() == null
                || event.status() == null
                || event.stage() == null) {
            throw reject("Invalid Agent result envelope");
        }
        if (event.report() != null
                && event.stage() != AgentExecutionStage.REPORT_GENERATED) {
            throw reject("Agent report requires REPORT_GENERATED stage");
        }
        if (event.stage() == AgentExecutionStage.REPORT_GENERATED
                && event.report() == null) {
            throw reject("REPORT_GENERATED result requires an Agent report");
        }
        if (event.report() != null
                && (event.agentRunId() == null
                || event.report().markdown() == null
                || event.report().contentSha256() == null
                || event.report().title() == null
                || event.report().executiveSummary() == null
                || event.report().riskLevel() == null
                || event.report().provider() == null
                || event.report().model() == null)) {
            throw reject("Agent report is incomplete");
        }
    }

    private AmqpRejectAndDontRequeueException reject(String message) {
        return new AmqpRejectAndDontRequeueException(message);
    }
}
