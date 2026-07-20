package com.finagent.platform.audit.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.service.AuditTaskCommandService;
import com.finagent.platform.audit.service.AuditTaskQueryService;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.common.api.GlobalExceptionHandler;
import com.finagent.platform.config.SecurityConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuditTaskController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuditTaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditTaskCommandService commandService;

    @MockitoBean
    private AuditTaskQueryService queryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void shouldCreateTaskWithAuditCreatePermission() throws Exception {
        AuditTaskDetailResponse response = response(501L, 0L);
        when(commandService.create(
                eq(new AuthenticatedActor(100L, 10L)),
                any(CreateAuditTaskRequest.class),
                eq("request-1")))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/audit-tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-ID", "request-1")
                        .content("""
                                {
                                  "fileVersionId": 30,
                                  "taskName": "July expense audit"
                                }
                                """)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:create"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.task.id").value(501))
                .andExpect(jsonPath("$.task.currentState")
                        .value("UPLOADED"));
    }

    @Test
    void shouldRejectCreateWithoutAuditCreatePermission() throws Exception {
        mockMvc.perform(post("/api/v1/audit-tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileVersionId": 30,
                                  "taskName": "July expense audit"
                                }
                                """)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void shouldValidateCreateRequest() throws Exception {
        mockMvc.perform(post("/api/v1/audit-tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileVersionId": 0,
                                  "taskName": " "
                                }
                                """)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:create"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.fileVersionId").exists())
                .andExpect(jsonPath("$.fieldErrors.taskName").exists());
    }

    @Test
    void shouldRejectUnknownStateAsMalformedRequest() throws Exception {
        mockMvc.perform(post("/api/v1/audit-tasks/501/transitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetState": "NOT_A_STATE",
                                  "expectedVersion": 0,
                                  "reasonCode": "TEST_REASON"
                                }
                                """)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:create"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void shouldListTasksWithAuditReadPermission() throws Exception {
        when(queryService.list(new AuthenticatedActor(100L, 10L)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/audit-tasks")
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "audit:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    private AuditTaskDetailResponse response(Long taskId, long version) {
        AuditTaskSummaryResponse summary = new AuditTaskSummaryResponse(
                taskId,
                "July expense audit",
                20L,
                30L,
                1,
                "expenses.xlsx",
                AuditTaskState.UPLOADED,
                null,
                version,
                100L,
                "Auditor",
                null,
                null);
        return new AuditTaskDetailResponse(summary, List.of());
    }
}
