package com.finagent.platform.integration.api;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.time.Instant;

public record AgentToolCallResponse(
        int sequence,
        @JsonAlias("tool_name") String toolName,
        int attempt,
        String status,
        @JsonAlias("duration_ms") double durationMs,
        @JsonAlias("input_ref") String inputRef,
        @JsonAlias("output_ref") String outputRef,
        AgentToolCallErrorResponse error,
        @JsonAlias("started_at") Instant startedAt,
        @JsonAlias("finished_at") Instant finishedAt) {
}
