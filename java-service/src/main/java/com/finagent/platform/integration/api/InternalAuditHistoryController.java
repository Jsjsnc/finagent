package com.finagent.platform.integration.api;

import com.finagent.platform.integration.service.InternalAuditHistoryService;
import com.finagent.platform.integration.service.InternalServiceTokenVerifier;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/audit-history")
public class InternalAuditHistoryController {

    private final InternalServiceTokenVerifier tokenVerifier;
    private final InternalAuditHistoryService service;

    public InternalAuditHistoryController(
            InternalServiceTokenVerifier tokenVerifier,
            InternalAuditHistoryService service) {
        this.tokenVerifier = tokenVerifier;
        this.service = service;
    }

    @GetMapping
    public List<InternalAuditHistoryResponse> query(
            @RequestHeader(value = "X-Internal-Service-Token", required = false)
            String serviceToken,
            @RequestParam Long organizationId,
            @RequestParam(required = false) Long excludeTaskId,
            @RequestParam(defaultValue = "10") int limit) {
        tokenVerifier.requireValid(serviceToken);
        return service.query(organizationId, excludeTaskId, limit);
    }
}
