INSERT INTO permissions (code, name, description)
VALUES
    ('policy:read', '查看费用制度', '查看组织内已维护的费用报销制度'),
    ('policy:manage', '管理费用制度', '创建制度版本并发布或停用制度'),
    ('setting:read', '查看合规设置', '查看费用合规预审参数'),
    ('setting:manage', '管理合规设置', '修改费用合规预审参数');

INSERT INTO role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM roles role
JOIN permissions permission
WHERE role.code = 'ADMIN'
  AND permission.code IN (
      'policy:read', 'policy:manage', 'setting:read', 'setting:manage');

INSERT INTO role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM roles role
JOIN permissions permission
WHERE role.code IN ('AUDITOR', 'REVIEWER')
  AND permission.code IN ('policy:read', 'setting:read');

CREATE TABLE policy_documents (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    policy_code VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    current_version_number INT NOT NULL DEFAULT 1,
    created_by BIGINT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_policy_documents_org_code UNIQUE (organization_id, policy_code),
    CONSTRAINT fk_policy_documents_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_policy_documents_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE policy_versions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    policy_document_id BIGINT NOT NULL,
    version_number INT NOT NULL,
    content_markdown MEDIUMTEXT NOT NULL,
    effective_from DATE NULL,
    expires_on DATE NULL,
    change_summary VARCHAR(500) NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_policy_versions_document_number UNIQUE (
        policy_document_id, version_number),
    CONSTRAINT fk_policy_versions_document FOREIGN KEY (
        policy_document_id) REFERENCES policy_documents (id),
    CONSTRAINT fk_policy_versions_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_policy_documents_org_status
    ON policy_documents (organization_id, status, updated_at DESC);

CREATE TABLE compliance_settings (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    setting_key VARCHAR(128) NOT NULL,
    display_name VARCHAR(128) NOT NULL,
    setting_value VARCHAR(2000) NOT NULL,
    value_type VARCHAR(32) NOT NULL,
    description VARCHAR(500) NULL,
    updated_by BIGINT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_compliance_settings_org_key UNIQUE (organization_id, setting_key),
    CONSTRAINT fk_compliance_settings_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_compliance_settings_updater FOREIGN KEY (updated_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO compliance_settings (
    organization_id, setting_key, display_name, setting_value,
    value_type, description)
VALUES
    (1, 'submission_deadline_days', '报销提交期限', '30', 'INTEGER',
     '费用发生后允许提交的自然日数'),
    (1, 'split_window_days', '拆分报销识别窗口', '3', 'INTEGER',
     '同一员工、商户和费用类型合并检查的日期窗口'),
    (1, 'split_min_transactions', '拆分报销最少笔数', '2', 'INTEGER',
     '触发疑似拆分识别所需的最少交易笔数'),
    (1, 'high_amount_threshold', '大额费用阈值', '10000.00', 'DECIMAL',
     '单笔金额达到该值时标记为高风险'),
    (1, 'expense_limit.住宿费', '住宿费单笔限额', '500.00', 'DECIMAL',
     '普通员工住宿费用单笔限额'),
    (1, 'expense_limit.餐饮费', '餐饮费单笔限额', '200.00', 'DECIMAL',
     '餐饮费用单笔限额'),
    (1, 'expense_limit.通讯费', '通讯费单笔限额', '300.00', 'DECIMAL',
     '通讯费用单笔限额'),
    (1, 'expense_limit.交通费', '交通费单笔限额', '1000.00', 'DECIMAL',
     '交通费用单笔限额');
