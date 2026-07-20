package com.finagent.platform.audit.model;

public enum AuditTaskState {
    UPLOADED,
    PARSED,
    VALIDATED,
    ANALYZED,
    POLICY_CHECKED,
    WAITING_FOR_HUMAN,
    REPORT_GENERATED,
    COMPLETED,
    FAILED,
    CANCELLED
}
