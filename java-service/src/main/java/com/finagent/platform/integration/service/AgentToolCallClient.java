package com.finagent.platform.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.finagent.platform.integration.api.AgentToolCallListResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class AgentToolCallClient {

    private final RestClient restClient;

    public AgentToolCallClient(RestClient agentServiceRestClient) {
        this.restClient = agentServiceRestClient;
    }

    public AgentToolCallListResponse list(String runId) {
        try {
            AgentToolCallListResponse response = restClient.get()
                    .uri("/api/v1/agent/runs/{runId}/tool-calls", runId)
                    .retrieve()
                    .body(AgentToolCallListResponse.class);
            if (response == null) {
                throw unavailable("Agent 服务返回空的工具调用结果", null);
            }
            return response;
        } catch (RestClientResponseException exception) {
            HttpStatus status = exception.getStatusCode().value() == 404
                    ? HttpStatus.NOT_FOUND
                    : HttpStatus.BAD_GATEWAY;
            throw new IntegrationException(
                    "AGENT_TOOL_CALL_QUERY_FAILED",
                    status,
                    "无法读取 Agent 工具调用轨迹");
        } catch (RestClientException exception) {
            throw unavailable("Agent 服务暂时不可用", exception);
        }
    }

    public JsonNode reviewContext(String runId) {
        try {
            JsonNode response = restClient.get()
                    .uri("/api/v1/agent/runs/{runId}/review-context", runId)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null) {
                throw unavailable("Agent 服务返回空的人工复核上下文", null);
            }
            return response;
        } catch (RestClientResponseException exception) {
            HttpStatus status = exception.getStatusCode().value() == 404
                    ? HttpStatus.NOT_FOUND
                    : HttpStatus.BAD_GATEWAY;
            throw new IntegrationException(
                    "AGENT_REVIEW_CONTEXT_QUERY_FAILED",
                    status,
                    "无法读取 Agent 人工复核上下文");
        } catch (RestClientException exception) {
            throw unavailable("Agent 服务暂时不可用", exception);
        }
    }

    private IntegrationException unavailable(
            String message,
            Exception cause) {
        IntegrationException exception = new IntegrationException(
                "AGENT_SERVICE_UNAVAILABLE",
                HttpStatus.BAD_GATEWAY,
                message);
        if (cause != null) {
            exception.initCause(cause);
        }
        return exception;
    }
}
