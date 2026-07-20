package com.finagent.platform.integration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.audit.model.AuditRiskLevel;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.audit.repository.TaskStateHistoryRepository;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.integration.messaging.AgentExecutionResultEvent;
import com.finagent.platform.integration.messaging.AgentExecutionReport;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.InboxMessageRepository;
import com.finagent.platform.report.model.AuditReportEntity;
import com.finagent.platform.report.repository.AuditReportRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AgentResultMessageListenerTest {

    @Mock
    private InboxMessageRepository inboxRepository;

    @Mock
    private AgentExecutionRepository executionRepository;

    @Mock
    private AuditTaskRepository taskRepository;

    @Mock
    private TaskStateHistoryRepository historyRepository;

    @Mock
    private AuditReportRepository reportRepository;

    private AgentResultMessageListener listener;

    @BeforeEach
    void setUp() {
        listener = new AgentResultMessageListener(
                inboxRepository,
                executionRepository,
                taskRepository,
                historyRepository,
                reportRepository);
    }

    @Test
    void shouldPersistReportAndAdvanceCompletedResultToCompleted() {
        AuditTaskEntity task = task();
        AgentExecutionEntity execution = execution(task);
        AgentExecutionResultEvent event = event(
                AgentExecutionStatus.COMPLETED,
                AgentExecutionStage.REPORT_GENERATED,
                AuditRiskLevel.LOW,
                null,
                report());
        prepare(event, execution);
        when(reportRepository.findMaxVersionByTaskId(501L)).thenReturn(0);

        listener.handle(event);

        assertThat(task.getCurrentState()).isEqualTo(AuditTaskState.COMPLETED);
        assertThat(task.getRiskLevel()).isEqualTo(AuditRiskLevel.LOW);
        assertThat(execution.getStatus())
                .isEqualTo(AgentExecutionStatus.COMPLETED);
        ArgumentCaptor<List<TaskStateHistoryEntity>> histories =
                historyCaptor();
        verify(historyRepository).saveAll(histories.capture());
        assertThat(histories.getValue())
                .extracting(TaskStateHistoryEntity::getToState)
                .containsExactly(
                        AuditTaskState.PARSED,
                        AuditTaskState.VALIDATED,
                        AuditTaskState.ANALYZED,
                        AuditTaskState.POLICY_CHECKED,
                        AuditTaskState.REPORT_GENERATED,
                        AuditTaskState.COMPLETED);
        verify(reportRepository).save(any(AuditReportEntity.class));
        verify(inboxRepository).save(any());
    }

    @Test
    void shouldRouteInvalidDataToWaitingAfterParsed() {
        AuditTaskEntity task = task();
        AgentExecutionEntity execution = execution(task);
        AgentExecutionResultEvent event = event(
                AgentExecutionStatus.WAITING_FOR_HUMAN,
                AgentExecutionStage.VALIDATED,
                null,
                "DATA_CORRECTION_REQUIRED",
                null);
        prepare(event, execution);

        listener.handle(event);

        assertThat(task.getCurrentState())
                .isEqualTo(AuditTaskState.WAITING_FOR_HUMAN);
        ArgumentCaptor<List<TaskStateHistoryEntity>> histories =
                historyCaptor();
        verify(historyRepository).saveAll(histories.capture());
        assertThat(histories.getValue())
                .extracting(TaskStateHistoryEntity::getToState)
                .containsExactly(
                        AuditTaskState.PARSED,
                        AuditTaskState.WAITING_FOR_HUMAN);
    }

    @Test
    void shouldIgnoreAlreadyProcessedResultMessage() {
        AgentExecutionResultEvent event = event(
                AgentExecutionStatus.COMPLETED,
                AgentExecutionStage.REPORT_GENERATED,
                AuditRiskLevel.LOW,
                null,
                report());
        when(inboxRepository.existsById(event.messageId()))
                .thenReturn(true);

        listener.handle(event);

        verify(executionRepository, never())
                .findByRequestMessageId(any());
        verify(taskRepository, never()).save(any());
    }

    private void prepare(
            AgentExecutionResultEvent event,
            AgentExecutionEntity execution) {
        when(inboxRepository.existsById(event.messageId()))
                .thenReturn(false);
        when(executionRepository.findByRequestMessageId(
                event.requestMessageId()))
                .thenReturn(Optional.of(execution));
    }

    private AuditTaskEntity task() {
        OrganizationEntity organization = mock(OrganizationEntity.class);
        when(organization.getId()).thenReturn(10L);
        AuditTaskEntity task = AuditTaskEntity.create(
                organization,
                mock(FileVersionEntity.class),
                "July audit",
                mock(UserEntity.class));
        ReflectionTestUtils.setField(task, "id", 501L);
        return task;
    }

    private AgentExecutionEntity execution(AuditTaskEntity task) {
        return AgentExecutionEntity.create(
                task,
                "11111111-1111-4111-8111-111111111111",
                100L,
                "correlation-001");
    }

    private AgentExecutionResultEvent event(
            AgentExecutionStatus status,
            AgentExecutionStage stage,
            AuditRiskLevel riskLevel,
            String waitReason,
            AgentExecutionReport report) {
        return new AgentExecutionResultEvent(
                AgentExecutionResultEvent.SCHEMA_VERSION,
                "22222222-2222-4222-8222-222222222222",
                AgentExecutionResultEvent.EVENT_TYPE,
                Instant.now(),
                "correlation-001",
                "11111111-1111-4111-8111-111111111111",
                "11111111-1111-4111-8111-111111111111",
                501L,
                10L,
                "11111111-1111-4111-8111-111111111111",
                status,
                stage,
                riskLevel,
                status == AgentExecutionStatus.COMPLETED,
                waitReason,
                null,
                report);
    }

    private AgentExecutionReport report() {
        String markdown = "# July audit report";
        return new AgentExecutionReport(
                "July audit report",
                "No anomaly",
                AuditRiskLevel.LOW,
                true,
                1,
                new BigDecimal("86.50"),
                0,
                markdown,
                sha256(markdown),
                List.of(),
                "mock",
                "deterministic-template-v1");
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ArgumentCaptor<List<TaskStateHistoryEntity>> historyCaptor() {
        return ArgumentCaptor.forClass((Class) List.class);
    }
}
