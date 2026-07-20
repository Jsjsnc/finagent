package com.finagent.platform.integration.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "integration_inbox")
public class InboxMessageEntity {

    @Id
    @Column(name = "message_id", length = 36)
    private String messageId;

    @Column(name = "event_type", nullable = false, length = 128)
    private String eventType;

    @CreationTimestamp
    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected InboxMessageEntity() {
    }

    private InboxMessageEntity(String messageId, String eventType) {
        this.messageId = messageId;
        this.eventType = eventType;
    }

    public static InboxMessageEntity create(
            String messageId,
            String eventType) {
        return new InboxMessageEntity(messageId, eventType);
    }

    public String getMessageId() {
        return messageId;
    }

    public String getEventType() {
        return eventType;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
