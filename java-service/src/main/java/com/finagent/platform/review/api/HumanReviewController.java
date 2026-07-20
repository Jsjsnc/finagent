package com.finagent.platform.review.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.review.service.HumanReviewService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-tasks/{taskId}/human-reviews")
@SecurityRequirement(name = "bearerAuth")
public class HumanReviewController {

    private final HumanReviewService service;

    public HumanReviewController(HumanReviewService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('audit:review')")
    public HumanReviewResponse submit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long taskId,
            @Valid @RequestBody SubmitHumanReviewRequest request,
            @RequestHeader(value = "X-Correlation-ID", required = false)
            String correlationId) {
        return service.submit(
                AuthenticatedActor.from(jwt),
                taskId,
                request,
                correlationId);
    }
}
