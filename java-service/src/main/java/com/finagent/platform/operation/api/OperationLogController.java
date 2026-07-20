package com.finagent.platform.operation.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.operation.service.OperationLogQueryService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operation-logs")
@SecurityRequirement(name = "bearerAuth")
public class OperationLogController {

    private final OperationLogQueryService queryService;

    public OperationLogController(OperationLogQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public List<OperationLogResponse> list(
            @AuthenticationPrincipal Jwt jwt) {
        return queryService.list(AuthenticatedActor.from(jwt));
    }
}
