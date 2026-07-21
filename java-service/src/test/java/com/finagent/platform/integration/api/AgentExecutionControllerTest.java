package com.finagent.platform.integration.api;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.common.api.GlobalExceptionHandler;
import com.finagent.platform.config.SecurityConfig;
import com.finagent.platform.integration.messaging.AgentExecutionStage;
import com.finagent.platform.integration.messaging.AgentExecutionStatus;
import com.finagent.platform.integration.service.AgentExecutionDispatchService;
import com.finagent.platform.integration.service.AgentToolCallQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AgentExecutionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AgentExecutionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AgentExecutionDispatchService service;

    @MockitoBean
    private AgentToolCallQueryService toolCallQueryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void shouldDispatchAgentExecutionAsAccepted() throws Exception {
        when(service.dispatch(
                eq(new AuthenticatedActor(100L, 10L)),
                eq(501L),
                eq("correlation-001")))
                .thenReturn(response());

        mockMvc.perform(post(
                        "/api/v1/audit-tasks/501/agent-execution")
                        .header("X-Correlation-ID", "correlation-001")
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:create"))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.auditTaskId").value(501))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldRequireAuditReadPermissionForExecutionQuery()
            throws Exception {
        mockMvc.perform(get(
                        "/api/v1/audit-tasks/501/agent-execution")
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:create"))))
                .andExpect(status().isForbidden());
    }

    private AgentExecutionResponse response() {
        return new AgentExecutionResponse(
                1L,
                501L,
                "11111111-1111-4111-8111-111111111111",
                null,
                AgentExecutionStatus.PENDING,
                AgentExecutionStage.UPLOADED,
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
