package com.finagent.platform.policy.api;

import com.finagent.platform.integration.service.InternalServiceTokenVerifier;
import com.finagent.platform.policy.service.PolicyService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/policies")
public class InternalPolicyController {

    private final InternalServiceTokenVerifier tokenVerifier;
    private final PolicyService service;

    public InternalPolicyController(
            InternalServiceTokenVerifier tokenVerifier,
            PolicyService service) {
        this.tokenVerifier = tokenVerifier;
        this.service = service;
    }

    @GetMapping
    public List<InternalPolicySnapshotResponse> list(
            @RequestHeader(value = "X-Internal-Service-Token", required = false)
            String serviceToken,
            @RequestParam Long organizationId) {
        tokenVerifier.requireValid(serviceToken);
        return service.publishedSnapshots(organizationId);
    }
}
