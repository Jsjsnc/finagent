package com.finagent.platform.integration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.integration.api.AgentExecutionResponse;
import com.finagent.platform.integration.api.AgentToolCallListResponse;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgentToolCallQueryServiceTest {

    private static final AuthenticatedActor ACTOR =
            new AuthenticatedActor(100L, 10L);

    private final AgentExecutionDispatchService executionService =
            mock(AgentExecutionDispatchService.class);
    private final AgentToolCallClient client = mock(AgentToolCallClient.class);
    private final AgentToolCallQueryService service =
            new AgentToolCallQueryService(executionService, client);

    @Test
    void shouldQueryToolCallsForAuthorizedTaskExecution() {
        when(executionService.get(ACTOR, 501L))
                .thenReturn(execution("run-001"));
        AgentToolCallListResponse expected =
                new AgentToolCallListResponse("run-001", List.of());
        when(client.list("run-001")).thenReturn(expected);

        AgentToolCallListResponse actual = service.list(ACTOR, 501L);

        assertThat(actual).isSameAs(expected);
        verify(client).list("run-001");
    }

    @Test
    void shouldRejectQueryBeforeAgentRunIsReady() {
        when(executionService.get(ACTOR, 501L))
                .thenReturn(execution(null));

        assertThatThrownBy(() -> service.list(ACTOR, 501L))
                .isInstanceOf(IntegrationException.class)
                .hasMessageContaining("尚未创建");
    }

    private AgentExecutionResponse execution(String runId) {
        return new AgentExecutionResponse(
                1L,
                501L,
                "11111111-1111-4111-8111-111111111111",
                runId,
                AgentExecutionStatus.RUNNING,
                AgentExecutionStage.ANALYZED,
                null,
                null,
                null,
                null,
                null,
                "correlation-001",
                0,
                null,
                null,
                null);
    }
}
