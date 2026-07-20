CREATE TABLE human_reviews (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    command_message_id VARCHAR(36) NOT NULL,
    action VARCHAR(32) NOT NULL,
    comment VARCHAR(1000) NULL,
    reviewer_id BIGINT NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_human_reviews_task UNIQUE (task_id),
    CONSTRAINT uk_human_reviews_command UNIQUE (command_message_id),
    CONSTRAINT fk_human_reviews_task FOREIGN KEY (task_id) REFERENCES audit_tasks (id),
    CONSTRAINT fk_human_reviews_reviewer FOREIGN KEY (reviewer_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE audit_reports (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    version_number INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    executive_summary VARCHAR(2000) NOT NULL,
    risk_level VARCHAR(32) NOT NULL,
    audit_passed BOOLEAN NOT NULL,
    row_count INT NOT NULL,
    total_amount DECIMAL(19, 2) NOT NULL,
    anomaly_count INT NOT NULL,
    markdown_content MEDIUMTEXT NOT NULL,
    content_sha256 CHAR(64) NOT NULL,
    provider VARCHAR(64) NOT NULL,
    model_name VARCHAR(128) NOT NULL,
    agent_run_id VARCHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_audit_reports_task_version UNIQUE (task_id, version_number),
    CONSTRAINT fk_audit_reports_task FOREIGN KEY (task_id) REFERENCES audit_tasks (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_audit_reports_task_created
    ON audit_reports (task_id, created_at DESC);

CREATE TABLE audit_report_evidence (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    report_id BIGINT NOT NULL,
    sequence_no INT NOT NULL,
    evidence_type VARCHAR(32) NOT NULL,
    source_ref VARCHAR(255) NOT NULL,
    title VARCHAR(255) NOT NULL,
    excerpt VARCHAR(2000) NOT NULL,
    CONSTRAINT uk_audit_report_evidence_sequence UNIQUE (report_id, sequence_no),
    CONSTRAINT fk_audit_report_evidence_report FOREIGN KEY (report_id) REFERENCES audit_reports (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
