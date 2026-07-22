package com.finagent.platform.policy.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.policy.service.PolicyService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/policies")
@SecurityRequirement(name = "bearerAuth")
public class PolicyController {

    private final PolicyService service;

    public PolicyController(PolicyService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('policy:read')")
    public List<PolicyDocumentResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(AuthenticatedActor.from(jwt));
    }

    @GetMapping("/{policyId}")
    @PreAuthorize("hasAuthority('policy:read')")
    public PolicyDocumentResponse get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long policyId) {
        return service.get(AuthenticatedActor.from(jwt), policyId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('policy:manage')")
    public PolicyDocumentResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PolicyVersionRequest request) {
        return service.create(AuthenticatedActor.from(jwt), request);
    }

    @PostMapping("/{policyId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('policy:manage')")
    public PolicyDocumentResponse addVersion(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long policyId,
            @Valid @RequestBody PolicyVersionRequest request) {
        return service.addVersion(AuthenticatedActor.from(jwt), policyId, request);
    }
}
