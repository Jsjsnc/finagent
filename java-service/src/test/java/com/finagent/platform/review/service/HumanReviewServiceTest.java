package com.finagent.platform.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.review.api.SubmitHumanReviewRequest;
import com.finagent.platform.review.model.HumanReviewAction;
import com.finagent.platform.review.model.HumanReviewEntity;
import com.finagent.platform.review.repository.HumanReviewRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class HumanReviewServiceTest {

    @Mock AuditTaskRepository taskRepository;
    @Mock AgentExecutionRepository executionRepository;
    @Mock HumanReviewRepository reviewRepository;
    @Mock UserRepository userRepository;
    @Mock OutboxMessageRepository outboxRepository;
    @Mock OperationLogService operationLogService;

    private HumanReviewService service;

    @BeforeEach
    void setUp() {
        IntegrationProperties properties = new IntegrationProperties(
                "12345678901234567890123456789012",
                "finagent.audit",
                "requests",
                "results",
                "audit.agent.requested.v1",
                "audit.agent.result.v1",
                1000,
                10);
        service = new HumanReviewService(
                taskRepository,
                executionRepository,
                reviewRepository,
                userRepository,
                outboxRepository,
                operationLogService,
                properties,
                new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void shouldWriteReviewAndResumeCommandInOneServiceCall() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        AuditTaskEntity task = mock(AuditTaskEntity.class);
        AgentExecutionEntity execution = mock(AgentExecutionEntity.class);
        UserEntity reviewer = reviewer();
        when(task.getId()).thenReturn(501L);
        when(task.getCurrentState()).thenReturn(AuditTaskState.WAITING_FOR_HUMAN);
        when(task.getVersion()).thenReturn(3L);
        when(taskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));
        when(reviewRepository.findByTaskId(501L)).thenReturn(Optional.empty());
        when(executionRepository.findByTaskId(501L)).thenReturn(Optional.of(execution));
        when(execution.getStatus()).thenReturn(AgentExecutionStatus.WAITING_FOR_HUMAN);
        when(execution.getWaitReason()).thenReturn("HIGH_RISK_REVIEW");
        when(execution.getAgentRunId()).thenReturn("11111111-1111-4111-8111-111111111111");
        when(execution.getRequestMessageId())
                .thenReturn("22222222-2222-4222-8222-222222222222");
        when(userRepository.findById(100L)).thenReturn(Optional.of(reviewer));
        when(reviewRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            HumanReviewEntity review = invocation.getArgument(0);
            ReflectionTestUtils.setField(review, "id", 1L);
            ReflectionTestUtils.setField(review, "createdAt", Instant.now());
            return review;
        });

        var response = service.submit(
                actor,
                501L,
                new SubmitHumanReviewRequest(
                        HumanReviewAction.APPROVE,
                        " supporting evidence checked ",
                        3L),
                "correlation-001");

        assertThat(response.action()).isEqualTo("APPROVE");
        assertThat(response.comment()).isEqualTo("supporting evidence checked");
        ArgumentCaptor<OutboxMessageEntity> outbox =
                ArgumentCaptor.forClass(OutboxMessageEntity.class);
        verify(outboxRepository).save(outbox.capture());
        assertThat(outbox.getValue().getEventType())
                .isEqualTo("AUDIT_AGENT_RESUME_REQUESTED");
        assertThat(outbox.getValue().getPayloadJson())
                .containsEntry("requestMessageId", execution.getRequestMessageId())
                .containsEntry("action", "APPROVE");
        verify(operationLogService).recordSuccess(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectStaleTaskVersionWithoutWritingOutbox() {
        AuditTaskEntity task = mock(AuditTaskEntity.class);
        when(task.getCurrentState()).thenReturn(AuditTaskState.WAITING_FOR_HUMAN);
        when(task.getVersion()).thenReturn(4L);
        when(taskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));
        when(reviewRepository.findByTaskId(501L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(
                new AuthenticatedActor(100L, 10L),
                501L,
                new SubmitHumanReviewRequest(HumanReviewAction.APPROVE, null, 3L),
                null))
                .isInstanceOf(IntegrationException.class)
                .hasMessageContaining("版本已变化");

        verify(outboxRepository, never()).save(any());
    }

    private UserEntity reviewer() {
        UserEntity reviewer = mock(UserEntity.class);
        OrganizationEntity organization = mock(OrganizationEntity.class);
        when(reviewer.getId()).thenReturn(100L);
        when(reviewer.getDisplayName()).thenReturn("人工复核员");
        when(reviewer.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(10L);
        return reviewer;
    }
}
