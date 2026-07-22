# FinAgent 数据库 ER 设计

## MySQL 业务数据库

Java 服务拥有业务数据和任务状态。下图只展示核心主键、外键与审计字段；完整约束以 `java-service/src/main/resources/db/migration` 中的 Flyway SQL 为准。

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ USERS : contains
    USERS ||--o{ USER_ROLES : assigned
    ROLES ||--o{ USER_ROLES : includes
    ROLES ||--o{ ROLE_PERMISSIONS : grants
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : includes

    ORGANIZATIONS ||--o{ FINANCIAL_FILES : owns
    USERS ||--o{ FINANCIAL_FILES : uploads
    FINANCIAL_FILES ||--|{ FILE_VERSIONS : versions
    USERS ||--o{ FILE_VERSIONS : creates
    ORGANIZATIONS ||--o{ FILE_UPLOAD_ATTEMPTS : records
    USERS ||--o{ FILE_UPLOAD_ATTEMPTS : performs

    ORGANIZATIONS ||--o{ AUDIT_TASKS : owns
    FILE_VERSIONS ||--o{ AUDIT_TASKS : binds
    USERS ||--o{ AUDIT_TASKS : creates
    AUDIT_TASKS ||--|{ TASK_STATE_HISTORY : transitions
    AUDIT_TASKS ||--o| AGENT_EXECUTIONS : drives
    USERS ||--o{ AGENT_EXECUTIONS : requests
    AUDIT_TASKS ||--o| HUMAN_REVIEWS : pauses_for
    USERS ||--o{ HUMAN_REVIEWS : reviews
    AUDIT_TASKS ||--o{ AUDIT_REPORTS : produces
    AUDIT_REPORTS ||--|{ AUDIT_REPORT_EVIDENCE : cites

    ORGANIZATIONS ||--o{ POLICY_DOCUMENTS : owns
    POLICY_DOCUMENTS ||--|{ POLICY_VERSIONS : versions
    USERS ||--o{ POLICY_VERSIONS : publishes
    ORGANIZATIONS ||--o{ COMPLIANCE_SETTINGS : configures
    USERS ||--o{ COMPLIANCE_SETTINGS : updates

    ORGANIZATIONS ||--o{ OPERATION_LOGS : audits
    USERS ||--o{ OPERATION_LOGS : acts

    ORGANIZATIONS {
        bigint id PK
        varchar code UK
        varchar status
    }
    USERS {
        bigint id PK
        bigint organization_id FK
        varchar username UK
        varchar password_hash
        bigint version
    }
    ROLES {
        bigint id PK
        varchar code UK
    }
    PERMISSIONS {
        bigint id PK
        varchar code UK
    }
    USER_ROLES {
        bigint user_id PK_FK
        bigint role_id PK_FK
    }
    ROLE_PERMISSIONS {
        bigint role_id PK_FK
        bigint permission_id PK_FK
    }
    FINANCIAL_FILES {
        bigint id PK
        bigint organization_id FK
        bigint owner_user_id FK
        int latest_version
    }
    FILE_VERSIONS {
        bigint id PK
        bigint file_id FK
        int version_number
        varchar storage_key UK
        char sha256
    }
    FILE_UPLOAD_ATTEMPTS {
        bigint id PK
        bigint organization_id FK
        bigint user_id FK
        varchar status
        varchar error_code
    }
    AUDIT_TASKS {
        bigint id PK
        bigint organization_id FK
        bigint file_version_id FK
        varchar current_state
        varchar risk_level
        bigint version
    }
    TASK_STATE_HISTORY {
        bigint id PK
        bigint task_id FK
        varchar from_state
        varchar to_state
        varchar actor_type
    }
    AGENT_EXECUTIONS {
        bigint id PK
        bigint task_id FK_UK
        char request_message_id UK
        char agent_run_id
        varchar status
        varchar stage
    }
    HUMAN_REVIEWS {
        bigint id PK
        bigint task_id FK_UK
        varchar command_message_id UK
        varchar action
        mediumtext finding_decisions_json
        bigint reviewer_id FK
    }
    AUDIT_REPORTS {
        bigint id PK
        bigint task_id FK
        int version_number
        char content_sha256
        varchar provider
        varchar model_name
    }
    AUDIT_REPORT_EVIDENCE {
        bigint id PK
        bigint report_id FK
        int sequence_no
        varchar evidence_type
        varchar source_ref
    }
    POLICY_DOCUMENTS {
        bigint id PK
        bigint organization_id FK
        varchar policy_code
        varchar status
        int current_version_number
    }
    POLICY_VERSIONS {
        bigint id PK
        bigint policy_id FK
        int version_number
        mediumtext content_markdown
        date effective_from
        bigint created_by FK
    }
    COMPLIANCE_SETTINGS {
        bigint id PK
        bigint organization_id FK
        varchar setting_key
        varchar setting_value
        varchar value_type
        bigint updated_by FK
        bigint version
    }
    OPERATION_LOGS {
        bigint id PK
        bigint organization_id FK
        bigint user_id FK
        varchar resource_type
        varchar correlation_id
        json detail_json
    }
```

`integration_outbox` 与 `integration_inbox` 故意不通过外键绑定业务聚合。消息表使用 `aggregate_type + aggregate_id`、稳定 `message_id` 和事件类型实现跨聚合传输，避免消息发布器与所有业务表形成强耦合。

## Python Agent SQLite

Python 不直接访问业务 MySQL。SQLite 保存单机 MVP 的 LangGraph checkpoint、可查询 Run 元数据、工具轨迹和结果消息幂等记录。

```mermaid
erDiagram
    AGENT_RUNS ||--o{ AGENT_TOOL_CALLS : records
    AGENT_RUNS {
        text run_id PK
        text thread_id UK
        text status
        text stage
        text file_sha256
        text risk_level
        text wait_reason
    }
    AGENT_TOOL_CALLS {
        integer id PK
        text run_id FK
        integer sequence_no
        text tool_name
        integer attempt
        text status
        real duration_ms
        text input_ref
        text output_ref
    }
    INTEGRATION_RESULTS {
        text request_message_id PK
        text result_message_id UK
        text result_json
        text created_at
    }
```

LangGraph 自有 checkpoint 表由框架管理，业务代码只通过 `thread_id` 恢复，不依赖其内部表结构。未来多实例部署时应把 checkpoint 迁移到共享数据库；当前 SQLite 选择是为了让应届生项目保持可理解和一键运行。
