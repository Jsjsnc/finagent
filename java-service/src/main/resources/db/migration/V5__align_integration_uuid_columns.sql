ALTER TABLE agent_executions
    MODIFY COLUMN request_message_id VARCHAR(36) NOT NULL,
    MODIFY COLUMN agent_run_id VARCHAR(36) NULL;

ALTER TABLE integration_outbox
    MODIFY COLUMN message_id VARCHAR(36) NOT NULL;

ALTER TABLE integration_inbox
    MODIFY COLUMN message_id VARCHAR(36) NOT NULL;
