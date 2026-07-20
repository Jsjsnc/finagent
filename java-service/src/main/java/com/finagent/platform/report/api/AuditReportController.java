package com.finagent.platform.report.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.report.service.AuditReportQueryService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-tasks/{taskId}/reports")
@SecurityRequirement(name = "bearerAuth")
public class AuditReportController {

    private final AuditReportQueryService service;

    public AuditReportController(AuditReportQueryService service) {
        this.service = service;
    }

    @GetMapping("/latest")
    @PreAuthorize("hasAuthority('audit:read')")
    public AuditReportResponse latest(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId) {
        return service.latest(AuthenticatedActor.from(jwt), taskId);
    }
}
