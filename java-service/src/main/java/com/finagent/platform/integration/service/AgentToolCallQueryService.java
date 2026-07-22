package com.finagent.platform.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.integration.api.AgentExecutionResponse;
import com.finagent.platform.integration.api.AgentToolCallListResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AgentToolCallQueryService {

    private final AgentExecutionDispatchService executionService;
    private final AgentToolCallClient client;

    public AgentToolCallQueryService(
            AgentExecutionDispatchService executionService,
            AgentToolCallClient client) {
        this.executionService = executionService;
        this.client = client;
    }

    public AgentToolCallListResponse list(
            AuthenticatedActor actor,
            Long taskId) {
        AgentExecutionResponse execution = executionService.get(actor, taskId);
        if (execution.agentRunId() == null || execution.agentRunId().isBlank()) {
            throw new IntegrationException(
                    "AGENT_RUN_NOT_READY",
                    HttpStatus.CONFLICT,
                    "Agent Run 尚未创建，暂时没有工具调用轨迹");
        }
        return client.list(execution.agentRunId());
    }

    public JsonNode reviewContext(
            AuthenticatedActor actor,
            Long taskId) {
        AgentExecutionResponse execution = executionService.get(actor, taskId);
        if (execution.agentRunId() == null || execution.agentRunId().isBlank()) {
            throw new IntegrationException(
                    "AGENT_RUN_NOT_READY",
                    HttpStatus.CONFLICT,
                    "Agent Run 尚未创建，暂时没有人工复核上下文");
        }
        return client.reviewContext(execution.agentRunId());
    }
}
