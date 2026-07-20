package com.finagent.platform.integration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.integration.api.AgentExecutionResponse;
import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import com.finagent.platform.operation.service.OperationLogService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AgentExecutionDispatchServiceTest {

    @Mock
    private AuditTaskRepository taskRepository;

    @Mock
    private AgentExecutionRepository executionRepository;

    @Mock
    private OutboxMessageRepository outboxRepository;

    @Mock
    private OperationLogService operationLogService;

    private AgentExecutionDispatchService service;

    @BeforeEach
    void setUp() {
        service = new AgentExecutionDispatchService(
                taskRepository,
                executionRepository,
                outboxRepository,
                operationLogService,
                properties(),
                new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void shouldCreateExecutionAndOutboxInOneCommand() {
        AuditTaskEntity task = task(AuditTaskState.UPLOADED);
        when(taskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));
        when(executionRepository.findByTaskId(501L))
                .thenReturn(Optional.empty());
        when(executionRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AgentExecutionResponse response = service.dispatch(
                new AuthenticatedActor(100L, 10L),
                501L,
                "correlation-001");

        assertThat(response.status()).isEqualTo(AgentExecutionStatus.PENDING);
        assertThat(response.auditTaskId()).isEqualTo(501L);
        ArgumentCaptor<OutboxMessageEntity> outboxCaptor =
                ArgumentCaptor.forClass(OutboxMessageEntity.class);
        verify(outboxRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getPayloadJson())
                .containsEntry("auditTaskId", 501L)
                .containsEntry("fileVersionId", 30L)
                .containsEntry("fileSha256", "a".repeat(64));
        verify(operationLogService).recordSuccess(
                any(),
                any(),
                any(),
                any(),
                any(),
                any());
    }

    @Test
    void shouldRejectTaskThatIsNoLongerUploaded() {
        AuditTaskEntity task = mock(AuditTaskEntity.class);
        when(task.getCurrentState()).thenReturn(AuditTaskState.PARSED);
        when(taskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));
        when(executionRepository.findByTaskId(501L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.dispatch(
                new AuthenticatedActor(100L, 10L),
                501L,
                null))
                .isInstanceOf(IntegrationException.class)
                .hasMessageContaining("UPLOADED");
    }

    private AuditTaskEntity task(AuditTaskState state) {
        AuditTaskEntity task = mock(AuditTaskEntity.class);
        OrganizationEntity organization = mock(OrganizationEntity.class);
        FileVersionEntity version = mock(FileVersionEntity.class);
        when(task.getId()).thenReturn(501L);
        when(task.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(10L);
        when(task.getCurrentState()).thenReturn(state);
        when(task.getFileVersion()).thenReturn(version);
        when(version.getId()).thenReturn(30L);
        when(version.getOriginalName()).thenReturn("expenses.xlsx");
        when(version.getSha256()).thenReturn("a".repeat(64));
        return task;
    }

    private IntegrationProperties properties() {
        return new IntegrationProperties(
                "a".repeat(32),
                "finagent.audit",
                "finagent.agent.requests",
                "finagent.agent.results",
                "audit.agent.requested.v1",
                "audit.agent.result.v1",
                1000,
                10);
    }
}
