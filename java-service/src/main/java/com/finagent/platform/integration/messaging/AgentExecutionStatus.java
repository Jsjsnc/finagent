package com.finagent.platform.integration.messaging;

public enum AgentExecutionStatus {
    PENDING,
    DISPATCHED,
    RUNNING,
    WAITING_FOR_HUMAN,
    COMPLETED,
    FAILED,
    CANCELLED
}
