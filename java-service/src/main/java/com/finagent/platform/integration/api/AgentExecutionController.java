package com.finagent.platform.integration.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.integration.service.AgentExecutionDispatchService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-tasks/{taskId}/agent-execution")
@SecurityRequirement(name = "bearerAuth")
public class AgentExecutionController {

    private final AgentExecutionDispatchService service;

    public AgentExecutionController(AgentExecutionDispatchService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('audit:create')")
    public AgentExecutionResponse dispatch(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId,
            @RequestHeader(
                    value = "X-Correlation-ID",
                    required = false)
            String correlationId) {
        return service.dispatch(
                AuthenticatedActor.from(jwt),
                taskId,
                correlationId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public AgentExecutionResponse get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId) {
        return service.get(AuthenticatedActor.from(jwt), taskId);
    }
}
