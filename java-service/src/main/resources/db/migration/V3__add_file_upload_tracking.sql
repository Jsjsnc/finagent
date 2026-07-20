ALTER TABLE file_versions
    ADD COLUMN original_name VARCHAR(255) NULL AFTER version_number;

UPDATE file_versions fv
JOIN financial_files ff ON ff.id = fv.file_id
SET fv.original_name = ff.original_name;

ALTER TABLE file_versions
    MODIFY COLUMN original_name VARCHAR(255) NOT NULL;

ALTER TABLE file_versions
    ADD CONSTRAINT uk_file_versions_file_sha256 UNIQUE (file_id, sha256);

CREATE TABLE file_upload_attempts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    requested_file_id BIGINT NULL,
    result_file_id BIGINT NULL,
    result_file_version_id BIGINT NULL,
    original_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    reported_size_bytes BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    error_code VARCHAR(128) NULL,
    error_message VARCHAR(1000) NULL,
    started_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    completed_at DATETIME(6) NULL,
    CONSTRAINT fk_file_upload_attempts_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_file_upload_attempts_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_file_upload_attempts_requested_file
        FOREIGN KEY (requested_file_id) REFERENCES financial_files (id),
    CONSTRAINT fk_file_upload_attempts_result_file
        FOREIGN KEY (result_file_id) REFERENCES financial_files (id),
    CONSTRAINT fk_file_upload_attempts_result_version
        FOREIGN KEY (result_file_version_id) REFERENCES file_versions (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_file_upload_attempts_org_started
    ON file_upload_attempts (organization_id, started_at DESC);

CREATE INDEX idx_file_upload_attempts_user_started
    ON file_upload_attempts (user_id, started_at DESC);
