package com.finagent.platform.integration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.model.AgentExecutionEntity;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.model.OutboxStatus;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxMessageRepository outboxRepository;

    @Mock
    private AgentExecutionRepository executionRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new OutboxPublisher(
                outboxRepository,
                executionRepository,
                rabbitTemplate,
                properties());
    }

    @Test
    void shouldPublishPendingMessageAndMarkExecutionDispatched() {
        OutboxMessageEntity outbox = outbox();
        AgentExecutionEntity execution = AgentExecutionEntity.create(
                mock(AuditTaskEntity.class),
                outbox.getMessageId(),
                100L,
                "correlation-001");
        when(outboxRepository
                .findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        any(), any(Instant.class)))
                .thenReturn(List.of(outbox));
        when(executionRepository.findByRequestMessageId(outbox.getMessageId()))
                .thenReturn(Optional.of(execution));

        publisher.publishPending();

        verify(rabbitTemplate).convertAndSend(
                anyString(),
                anyString(),
                any(),
                any(MessagePostProcessor.class));
        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(outbox.getPublishAttempts()).isEqualTo(1);
        assertThat(execution.getStatus())
                .isEqualTo(AgentExecutionStatus.DISPATCHED);
    }

    @Test
    void shouldKeepMessagePendingWhenBrokerPublishFails() {
        OutboxMessageEntity outbox = outbox();
        when(outboxRepository
                .findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        any(), any(Instant.class)))
                .thenReturn(List.of(outbox));
        doThrow(new AmqpException("broker unavailable"))
                .when(rabbitTemplate)
                .convertAndSend(
                        anyString(),
                        anyString(),
                        any(),
                        any(MessagePostProcessor.class));

        publisher.publishPending();

        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(outbox.getPublishAttempts()).isEqualTo(1);
        assertThat(outbox.getLastError()).contains("broker unavailable");
    }

    private OutboxMessageEntity outbox() {
        return OutboxMessageEntity.create(
                "11111111-1111-4111-8111-111111111111",
                "AUDIT_TASK",
                "501",
                "AUDIT_AGENT_REQUESTED",
                "audit.agent.requested.v1",
                Map.of("auditTaskId", 501));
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
