package com.finagent.platform.integration.api;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.util.List;

public record AgentToolCallListResponse(
        @JsonAlias("run_id") String runId,
        List<AgentToolCallResponse> items) {

    public AgentToolCallListResponse {
        items = List.copyOf(items);
    }
}
