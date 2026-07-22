package com.finagent.platform.setting.api;

import com.finagent.platform.integration.service.InternalServiceTokenVerifier;
import com.finagent.platform.setting.service.ComplianceSettingService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/compliance-settings")
public class InternalComplianceSettingController {

    private final InternalServiceTokenVerifier tokenVerifier;
    private final ComplianceSettingService service;

    public InternalComplianceSettingController(
            InternalServiceTokenVerifier tokenVerifier,
            ComplianceSettingService service) {
        this.tokenVerifier = tokenVerifier;
        this.service = service;
    }

    @GetMapping
    public List<ComplianceSettingResponse> list(
            @RequestHeader(value = "X-Internal-Service-Token", required = false)
            String serviceToken,
            @RequestParam Long organizationId) {
        tokenVerifier.requireValid(serviceToken);
        return service.listForOrganization(organizationId);
    }
}
