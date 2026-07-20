package com.finagent.platform.audit.api;

import com.finagent.platform.audit.service.AuditTaskCommandService;
import com.finagent.platform.audit.service.AuditTaskQueryService;
import com.finagent.platform.auth.service.AuthenticatedActor;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-tasks")
@SecurityRequirement(name = "bearerAuth")
public class AuditTaskController {

    private final AuditTaskCommandService commandService;
    private final AuditTaskQueryService queryService;

    public AuditTaskController(
            AuditTaskCommandService commandService,
            AuditTaskQueryService queryService) {
        this.commandService = commandService;
        this.queryService = queryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('audit:create')")
    public AuditTaskDetailResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateAuditTaskRequest request,
            @RequestHeader(
                    value = "X-Correlation-ID",
                    required = false)
            String correlationId) {
        return commandService.create(
                AuthenticatedActor.from(jwt),
                request,
                correlationId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public List<AuditTaskSummaryResponse> list(
            @AuthenticationPrincipal Jwt jwt) {
        return queryService.list(AuthenticatedActor.from(jwt));
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("hasAuthority('audit:read')")
    public AuditTaskDetailResponse get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId) {
        return queryService.get(
                AuthenticatedActor.from(jwt),
                taskId);
    }

    @PostMapping("/{taskId}/transitions")
    @PreAuthorize("hasAuthority('audit:create')")
    public AuditTaskDetailResponse transition(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId,
            @Valid @RequestBody TransitionAuditTaskRequest request,
            @RequestHeader(
                    value = "X-Correlation-ID",
                    required = false)
            String correlationId) {
        return commandService.transition(
                AuthenticatedActor.from(jwt),
                taskId,
                request,
                correlationId);
    }
}
