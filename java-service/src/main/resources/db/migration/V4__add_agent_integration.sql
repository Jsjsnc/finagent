CREATE TABLE agent_executions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    request_message_id CHAR(36) NOT NULL,
    agent_run_id CHAR(36) NULL,
    status VARCHAR(32) NOT NULL,
    stage VARCHAR(32) NOT NULL,
    risk_level VARCHAR(32) NULL,
    audit_passed BOOLEAN NULL,
    wait_reason VARCHAR(64) NULL,
    error_code VARCHAR(128) NULL,
    error_message VARCHAR(1000) NULL,
    requested_by BIGINT NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    completed_at DATETIME(6) NULL,
    CONSTRAINT uk_agent_executions_task UNIQUE (task_id),
    CONSTRAINT uk_agent_executions_request UNIQUE (request_message_id),
    CONSTRAINT fk_agent_executions_task FOREIGN KEY (task_id) REFERENCES audit_tasks (id),
    CONSTRAINT fk_agent_executions_requested_by FOREIGN KEY (requested_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_agent_executions_status_updated
    ON agent_executions (status, updated_at);

CREATE TABLE integration_outbox (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_id CHAR(36) NOT NULL,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    routing_key VARCHAR(128) NOT NULL,
    payload_json JSON NOT NULL,
    status VARCHAR(32) NOT NULL,
    publish_attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at DATETIME(6) NULL,
    last_error VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_integration_outbox_message UNIQUE (message_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_integration_outbox_pending
    ON integration_outbox (status, next_attempt_at, created_at);

CREATE TABLE integration_inbox (
    message_id CHAR(36) PRIMARY KEY,
    event_type VARCHAR(128) NOT NULL,
    processed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
