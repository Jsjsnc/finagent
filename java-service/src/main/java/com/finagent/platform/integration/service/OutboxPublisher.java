package com.finagent.platform.integration.service;

import com.finagent.platform.integration.config.IntegrationProperties;
import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.model.OutboxStatus;
import com.finagent.platform.integration.repository.AgentExecutionRepository;
import com.finagent.platform.integration.repository.OutboxMessageRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxPublisher {

    private final OutboxMessageRepository outboxRepository;
    private final AgentExecutionRepository executionRepository;
    private final RabbitTemplate rabbitTemplate;
    private final IntegrationProperties properties;

    public OutboxPublisher(
            OutboxMessageRepository outboxRepository,
            AgentExecutionRepository executionRepository,
            RabbitTemplate rabbitTemplate,
            IntegrationProperties properties) {
        this.outboxRepository = outboxRepository;
        this.executionRepository = executionRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    @Scheduled(
            fixedDelayString =
                    "${finagent.integration.outbox-poll-interval-ms:1000}")
    @Transactional
    public void publishPending() {
        List<OutboxMessageEntity> messages = outboxRepository
                .findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        OutboxStatus.PENDING,
                        Instant.now());
        for (OutboxMessageEntity message : messages) {
            publish(message);
        }
    }

    private void publish(OutboxMessageEntity outbox) {
        try {
            rabbitTemplate.convertAndSend(
                    properties.exchange(),
                    outbox.getRoutingKey(),
                    outbox.getPayloadJson(),
                    message -> {
                        message.getMessageProperties()
                                .setMessageId(outbox.getMessageId());
                        message.getMessageProperties()
                                .setType(outbox.getEventType());
                        message.getMessageProperties()
                                .setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
            outbox.markPublished();
            executionRepository
                    .findByRequestMessageId(outbox.getMessageId())
                    .ifPresent(execution -> execution.markDispatched());
        } catch (RuntimeException exception) {
            outbox.markPublishFailed(
                    exception.getMessage(),
                    properties.outboxMaxAttempts());
        }
    }
}
